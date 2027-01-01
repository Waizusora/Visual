//! XMP, IPTC-IIM, and ICC parsing primitives.
//!
//! Container-specific packet extraction remains the responsibility of format adapters.
//! These functions accept bounded packet payloads and never modify source image bytes.

use gamut_iptc::IimBlock;
use gamut_xmp::XmpMeta;
use moxcms::ColorProfile;

/// Parsed XMP graph and its number of top-level properties.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct XmpMetadata {
    pub properties: usize,
    pub canonical_packet: Vec<u8>,
}

/// Parsed IPTC-IIM dataset stream summary.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct IptcIimMetadata {
    pub dataset_count: usize,
    pub datasets: Vec<IptcDataset>,
}

/// One IPTC-IIM dataset, retaining raw bytes to avoid lossy charset assumptions.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct IptcDataset {
    pub record: u8,
    pub dataset: u8,
    pub raw_value: Vec<u8>,
}

/// ICC profile facts obtained after full profile validation by moxcms.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct IccProfileMetadata {
    pub color_space: String,
    pub profile_class: String,
    pub version: String,
    pub matrix_shaper: bool,
}

/// Errors from parsing metadata packet payloads.
#[derive(Debug, thiserror::Error)]
pub enum MetadataExtensionError {
    #[error("invalid XMP packet: {0}")]
    Xmp(String),
    #[error("invalid IPTC-IIM data: {0}")]
    Iptc(String),
    #[error("invalid ICC profile: {0}")]
    Icc(String),
}

/// Parses one XMP packet. The parser enforces UTF-8/XML and bounded nesting.
pub fn parse_xmp_packet(bytes: &[u8]) -> Result<XmpMetadata, MetadataExtensionError> {
    let parsed =
        XmpMeta::parse(bytes).map_err(|error| MetadataExtensionError::Xmp(error.to_string()))?;
    Ok(XmpMetadata {
        properties: parsed.properties.len(),
        canonical_packet: parsed.to_bytes(),
    })
}

/// Parses an IPTC-IIM dataset stream and preserves every dataset in wire order.
pub fn parse_iptc_iim(bytes: &[u8]) -> Result<IptcIimMetadata, MetadataExtensionError> {
    let parsed =
        IimBlock::parse(bytes).map_err(|error| MetadataExtensionError::Iptc(error.to_string()))?;
    let datasets = parsed
        .datasets
        .into_iter()
        .map(|dataset| IptcDataset {
            record: dataset.record,
            dataset: dataset.dataset,
            raw_value: dataset.data,
        })
        .collect::<Vec<_>>();
    Ok(IptcIimMetadata {
        dataset_count: datasets.len(),
        datasets,
    })
}

/// Validates an ICC profile and reports its core header/model properties.
pub fn inspect_icc_profile(bytes: &[u8]) -> Result<IccProfileMetadata, MetadataExtensionError> {
    let profile = ColorProfile::new_from_slice(bytes)
        .map_err(|error| MetadataExtensionError::Icc(error.to_string()))?;
    Ok(IccProfileMetadata {
        color_space: format!("{:?}", profile.color_space),
        profile_class: format!("{:?}", profile.profile_class),
        version: format!("{:?}", profile.version()),
        matrix_shaper: profile.is_matrix_shaper(),
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_and_canonicalizes_xmp_packet() {
        let mut packet = XmpMeta::new();
        packet.set_text(
            "http://purl.org/dc/elements/1.1/",
            "description",
            "Visual test",
        );
        let encoded = packet.to_bytes();
        let parsed = parse_xmp_packet(&encoded).expect("valid XMP");
        assert_eq!(parsed.properties, 1);
        let reparsed = XmpMeta::parse(&parsed.canonical_packet).expect("canonical XMP");
        assert_eq!(
            reparsed.get_text("http://purl.org/dc/elements/1.1/", "description"),
            Some("Visual test")
        );
    }

    #[test]
    fn parses_iptc_iim_and_preserves_dataset_order_and_bytes() {
        let block = IimBlock {
            datasets: vec![
                gamut_iptc::IimDataSet {
                    record: 2,
                    dataset: 0,
                    data: vec![0, 4],
                },
                gamut_iptc::IimDataSet {
                    record: 2,
                    dataset: 25,
                    data: b"landscape".to_vec(),
                },
            ],
        };
        let encoded = block.encode().expect("IIM fixture");
        let parsed = parse_iptc_iim(&encoded).expect("valid IIM");
        assert_eq!(parsed.dataset_count, 2);
        assert_eq!(parsed.datasets[1].raw_value, b"landscape");
        assert_eq!(
            (parsed.datasets[1].record, parsed.datasets[1].dataset),
            (2, 25)
        );
    }

    #[test]
    fn rejects_invalid_xmp_and_iptc_payloads() {
        assert!(parse_xmp_packet(b"<not-xmp/>").is_err());
        assert!(parse_iptc_iim(b"not IIM").is_err());
    }

    #[test]
    fn rejects_invalid_icc_profile() {
        assert!(inspect_icc_profile(b"acsp").is_err());
    }
}
