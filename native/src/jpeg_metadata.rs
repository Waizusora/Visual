//! JPEG APP-segment extraction for XMP, IPTC-IIM, and ICC metadata.
//!
//! This adapter parses marker framing only; it does not decode pixels or mutate the
//! source. Payload and segment-count limits bound memory and parser work.

use crate::metadata_extensions::{
    IccProfileMetadata, IptcIimMetadata, MetadataExtensionError, XmpMetadata, inspect_icc_profile,
    parse_iptc_iim, parse_xmp_packet,
};

const XMP_IDENTIFIER: &[u8] = b"http://ns.adobe.com/xap/1.0/\0";
const EXTENDED_XMP_IDENTIFIER: &[u8] = b"http://ns.adobe.com/xmp/extension/\0";
const PHOTOSHOP_IDENTIFIER: &[u8] = b"Photoshop 3.0\0";
const IPTC_RESOURCE_ID: u16 = 0x0404;
const ICC_IDENTIFIER: &[u8] = b"ICC_PROFILE\0";
const MAX_XMP_BYTES: usize = 4 * 1024 * 1024;
const MAX_IPTC_BYTES: usize = 1024 * 1024;
const MAX_ICC_BYTES: usize = 4 * 1024 * 1024;
const MAX_SEGMENTS: usize = 4096;

/// Container metadata extracted from JPEG APP segments.
#[derive(Debug, Clone, PartialEq, Eq, Default)]
pub struct JpegContainerMetadata {
    pub xmp: Option<XmpMetadata>,
    pub iptc: Option<IptcIimMetadata>,
    pub icc: Option<IccProfileMetadata>,
    /// Validated ICC bytes are retained for the later persistence/color pipeline.
    pub icc_profile: Option<Vec<u8>>,
    /// True when an Adobe Extended XMP chunk was seen. Extended packet assembly
    /// is deliberately not implemented in this stage.
    pub extended_xmp_present: bool,
}

/// Errors from JPEG marker framing or embedded metadata validation.
#[derive(Debug, thiserror::Error)]
pub enum JpegMetadataError {
    #[error("invalid JPEG: {0}")]
    InvalidJpeg(&'static str),
    #[error("JPEG metadata exceeds the configured {0} byte limit")]
    PayloadTooLarge(&'static str),
    #[error("malformed Photoshop APP13 resource block")]
    InvalidPhotoshopResource,
    #[error("duplicate or inconsistent JPEG ICC chunk sequence")]
    InvalidIccSequence,
    #[error("incomplete JPEG ICC chunk sequence")]
    IncompleteIccSequence,
    #[error("embedded metadata parser failed: {0}")]
    Extension(#[from] MetadataExtensionError),
}

/// Extracts standard XMP, Photoshop IPTC-IIM, and segmented ICC from JPEG APP
/// markers. Extended XMP is detected but not assembled in this implementation.
pub fn extract_jpeg_container_metadata(
    bytes: &[u8],
) -> Result<JpegContainerMetadata, JpegMetadataError> {
    if bytes.len() < 2 || bytes[0..2] != [0xff, 0xd8] {
        return Err(JpegMetadataError::InvalidJpeg("missing SOI marker"));
    }

    let mut result = JpegContainerMetadata::default();
    let mut offset = 2usize;
    let mut segment_count = 0usize;
    let mut iptc_bytes = Vec::new();
    let mut icc_chunks: Vec<Option<Vec<u8>>> = Vec::new();
    let mut icc_total = 0usize;

    while offset < bytes.len() {
        if bytes[offset] != 0xff {
            return Err(JpegMetadataError::InvalidJpeg("expected marker prefix"));
        }
        while offset < bytes.len() && bytes[offset] == 0xff {
            offset += 1;
        }
        if offset >= bytes.len() {
            return Err(JpegMetadataError::InvalidJpeg("truncated marker"));
        }
        let marker = bytes[offset];
        offset += 1;

        // SOS and EOI end the metadata-bearing header scan.
        if marker == 0xda || marker == 0xd9 {
            break;
        }
        // TEM and restart markers have no length field.
        if marker == 0x01 || (0xd0..=0xd7).contains(&marker) {
            continue;
        }
        if offset + 2 > bytes.len() {
            return Err(JpegMetadataError::InvalidJpeg("truncated segment length"));
        }
        let length = u16::from_be_bytes([bytes[offset], bytes[offset + 1]]) as usize;
        if length < 2 {
            return Err(JpegMetadataError::InvalidJpeg("invalid segment length"));
        }
        let payload_start = offset + 2;
        let segment_end = offset
            .checked_add(length)
            .ok_or(JpegMetadataError::InvalidJpeg("segment length overflow"))?;
        if segment_end > bytes.len() {
            return Err(JpegMetadataError::InvalidJpeg("truncated segment payload"));
        }
        let payload = &bytes[payload_start..segment_end];
        offset = segment_end;
        segment_count += 1;
        if segment_count > MAX_SEGMENTS {
            return Err(JpegMetadataError::InvalidJpeg("too many marker segments"));
        }

        match marker {
            0xe1 if payload.starts_with(XMP_IDENTIFIER) => {
                if result.xmp.is_some() {
                    return Err(JpegMetadataError::InvalidJpeg(
                        "duplicate standard XMP packet",
                    ));
                }
                let packet = &payload[XMP_IDENTIFIER.len()..];
                if packet.len() > MAX_XMP_BYTES {
                    return Err(JpegMetadataError::PayloadTooLarge("XMP"));
                }
                result.xmp = Some(parse_xmp_packet(packet)?);
            }
            0xe1 if payload.starts_with(EXTENDED_XMP_IDENTIFIER) => {
                result.extended_xmp_present = true;
            }
            0xe2 if payload.starts_with(ICC_IDENTIFIER) => {
                if payload.len() < ICC_IDENTIFIER.len() + 2 {
                    return Err(JpegMetadataError::InvalidIccSequence);
                }
                let sequence = payload[ICC_IDENTIFIER.len()] as usize;
                let count = payload[ICC_IDENTIFIER.len() + 1] as usize;
                if sequence == 0 || count == 0 || sequence > count {
                    return Err(JpegMetadataError::InvalidIccSequence);
                }
                if icc_chunks.is_empty() {
                    icc_chunks.resize_with(count, || None);
                } else if icc_chunks.len() != count {
                    return Err(JpegMetadataError::InvalidIccSequence);
                }
                let slot = &mut icc_chunks[sequence - 1];
                if slot.is_some() {
                    return Err(JpegMetadataError::InvalidIccSequence);
                }
                let chunk = &payload[ICC_IDENTIFIER.len() + 2..];
                icc_total = icc_total
                    .checked_add(chunk.len())
                    .ok_or(JpegMetadataError::PayloadTooLarge("ICC"))?;
                if icc_total > MAX_ICC_BYTES {
                    return Err(JpegMetadataError::PayloadTooLarge("ICC"));
                }
                *slot = Some(chunk.to_vec());
            }
            0xed if payload.starts_with(PHOTOSHOP_IDENTIFIER) => {
                extract_photoshop_iptc(
                    &payload[PHOTOSHOP_IDENTIFIER.len()..],
                    &mut iptc_bytes,
                )?;
            }
            _ => {}
        }
    }

    if !iptc_bytes.is_empty() {
        if iptc_bytes.len() > MAX_IPTC_BYTES {
            return Err(JpegMetadataError::PayloadTooLarge("IPTC"));
        }
        result.iptc = Some(parse_iptc_iim(&iptc_bytes)?);
    }

    if !icc_chunks.is_empty() {
        if icc_chunks.iter().any(Option::is_none) {
            return Err(JpegMetadataError::IncompleteIccSequence);
        }
        let mut profile = Vec::with_capacity(icc_total);
        for chunk in icc_chunks {
            profile.extend_from_slice(chunk.as_deref().expect("checked complete ICC sequence"));
        }
        result.icc = Some(inspect_icc_profile(&profile)?);
        result.icc_profile = Some(profile);
    }

    Ok(result)
}

fn extract_photoshop_iptc(
    resources: &[u8],
    iptc_output: &mut Vec<u8>,
) -> Result<(), JpegMetadataError> {
    let mut offset = 0usize;
    while offset < resources.len() {
        if resources.len() - offset < 7 || &resources[offset..offset + 4] != b"8BIM" {
            return Err(JpegMetadataError::InvalidPhotoshopResource);
        }
        offset += 4;
        let resource_id = u16::from_be_bytes([resources[offset], resources[offset + 1]]);
        offset += 2;

        let name_len = *resources
            .get(offset)
            .ok_or(JpegMetadataError::InvalidPhotoshopResource)? as usize;
        offset += 1;
        let name_padded = name_len + 1 + ((name_len + 1) % 2);
        if offset + name_padded > resources.len() {
            return Err(JpegMetadataError::InvalidPhotoshopResource);
        }
        offset += name_padded;

        if offset + 4 > resources.len() {
            return Err(JpegMetadataError::InvalidPhotoshopResource);
        }
        let data_len = u32::from_be_bytes([
            resources[offset],
            resources[offset + 1],
            resources[offset + 2],
            resources[offset + 3],
        ]) as usize;
        offset += 4;
        let padded_len = data_len + (data_len % 2);
        if offset
            .checked_add(padded_len)
            .is_none_or(|end| end > resources.len())
        {
            return Err(JpegMetadataError::InvalidPhotoshopResource);
        }
        if resource_id == IPTC_RESOURCE_ID {
            let new_len = iptc_output
                .len()
                .checked_add(data_len)
                .ok_or(JpegMetadataError::PayloadTooLarge("IPTC"))?;
            if new_len > MAX_IPTC_BYTES {
                return Err(JpegMetadataError::PayloadTooLarge("IPTC"));
            }
            iptc_output.extend_from_slice(&resources[offset..offset + data_len]);
        }
        offset += padded_len;
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use gamut_iptc::{IimBlock, IimDataSet};
    use gamut_xmp::XmpMeta;

    fn segment(marker: u8, payload: &[u8]) -> Vec<u8> {
        let length = u16::try_from(payload.len() + 2).expect("fixture segment fits");
        let mut out = vec![0xff, marker];
        out.extend_from_slice(&length.to_be_bytes());
        out.extend_from_slice(payload);
        out
    }

    fn jpeg_with_segments(segments: Vec<Vec<u8>>) -> Vec<u8> {
        let mut bytes = vec![0xff, 0xd8];
        for segment in segments {
            bytes.extend(segment);
        }
        bytes.extend_from_slice(&[0xff, 0xda, 0x00, 0x02]);
        bytes
    }

    fn xmp_packet() -> Vec<u8> {
        let mut packet = XmpMeta::new();
        packet.set_text("http://purl.org/dc/elements/1.1/", "title", "JPEG fixture");
        packet.to_bytes()
    }

    fn photoshop_iptc(iim: &[u8]) -> Vec<u8> {
        let mut payload = PHOTOSHOP_IDENTIFIER.to_vec();
        payload.extend_from_slice(b"8BIM");
        payload.extend_from_slice(&IPTC_RESOURCE_ID.to_be_bytes());
        payload.extend_from_slice(&[0, 0]); // empty Pascal name, padded to even size
        payload.extend_from_slice(&(iim.len() as u32).to_be_bytes());
        payload.extend_from_slice(iim);
        if iim.len() % 2 != 0 {
            payload.push(0);
        }
        payload
    }

    #[test]
    fn extracts_standard_xmp_from_app1() {
        let mut payload = XMP_IDENTIFIER.to_vec();
        payload.extend(xmp_packet());
        let jpeg = jpeg_with_segments(vec![segment(0xe1, &payload)]);
        let metadata = extract_jpeg_container_metadata(&jpeg).expect("valid XMP");
        assert_eq!(metadata.xmp.expect("XMP exists").properties, 1);
    }

    #[test]
    fn extracts_iptc_iim_from_photoshop_app13() {
        let iim = IimBlock {
            datasets: vec![IimDataSet {
                record: 2,
                dataset: 25,
                data: b"coast".to_vec(),
            }],
        }
        .encode()
        .expect("IIM fixture");
        let jpeg = jpeg_with_segments(vec![segment(0xed, &photoshop_iptc(&iim))]);
        let metadata = extract_jpeg_container_metadata(&jpeg).expect("valid IPTC");
        assert_eq!(
            metadata.iptc.expect("IPTC exists").datasets[0].raw_value,
            b"coast"
        );
    }

    #[test]
    fn rejects_incomplete_icc_chunk_sequence() {
        let mut payload = ICC_IDENTIFIER.to_vec();
        payload.extend_from_slice(&[1, 2]);
        payload.extend_from_slice(b"partial");
        let jpeg = jpeg_with_segments(vec![segment(0xe2, &payload)]);
        assert!(matches!(
            extract_jpeg_container_metadata(&jpeg),
            Err(JpegMetadataError::IncompleteIccSequence)
        ));
    }

    #[test]
    fn rejects_truncated_marker_payload() {
        let jpeg = [0xff, 0xd8, 0xff, 0xe1, 0x00, 0x08, 1, 2];
        assert!(extract_jpeg_container_metadata(&jpeg).is_err());
    }

    #[test]
    fn detects_extended_xmp_without_claiming_assembly() {
        let mut payload = EXTENDED_XMP_IDENTIFIER.to_vec();
        payload.extend_from_slice(b"extension");
        let jpeg = jpeg_with_segments(vec![segment(0xe1, &payload)]);
        let metadata = extract_jpeg_container_metadata(&jpeg).expect("marker is recognized");
        assert!(metadata.extended_xmp_present);
        assert!(metadata.xmp.is_none());
    }
}
