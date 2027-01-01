//! Read-only image metadata inspection.
//!
//! EXIF fields are retained as tag/value pairs so unknown and vendor-specific tags
//! are not silently discarded. XMP, IPTC and ICC extraction are separate follow-up
//! adapters; absence of EXIF never prevents the image from being displayed.

use std::collections::BTreeMap;
use std::fs::File;
use std::io::{BufReader, Cursor, Seek, SeekFrom};

use image::ImageReader;
use thiserror::Error;

/// Metadata extracted without modifying the source image.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ImageMetadata {
    pub width: u32,
    pub height: u32,
    pub exif_fields: BTreeMap<String, String>,
    pub exif_available: bool,
}

#[derive(Debug, Error)]
pub enum MetadataError {
    #[error("failed to open image: {0}")]
    Io(#[from] std::io::Error),
    #[error("unsupported or invalid image data: {0}")]
    Decode(#[from] image::ImageError),
}

/// Inspects image dimensions and EXIF tags from a filesystem path.
pub fn extract_metadata(path: impl AsRef<std::path::Path>) -> Result<ImageMetadata, MetadataError> {
    extract_metadata_from_file(File::open(path)?)
}

/// Inspects image dimensions and EXIF tags from an already-opened file descriptor.
///
/// The caller transfers ownership of the file to this function. EXIF is read first,
/// then the file cursor is reset before the image header is inspected.
pub fn extract_metadata_from_file(mut file: File) -> Result<ImageMetadata, MetadataError> {
    let exif_fields = file
        .try_clone()
        .ok()
        .and_then(|clone| read_exif(BufReader::new(clone)));

    file.seek(SeekFrom::Start(0))?;
    let (width, height) = ImageReader::new(BufReader::new(file))
        .with_guessed_format()?
        .into_dimensions()?;

    Ok(ImageMetadata {
        width,
        height,
        exif_available: exif_fields.is_some(),
        exif_fields: exif_fields.unwrap_or_default(),
    })
}

/// Byte-slice variant used by native tests and bounded in-memory callers.
pub fn extract_metadata_from_bytes(bytes: &[u8]) -> Result<ImageMetadata, MetadataError> {
    let (width, height) = ImageReader::new(Cursor::new(bytes))
        .with_guessed_format()?
        .into_dimensions()?;
    let exif_fields = read_exif(BufReader::new(Cursor::new(bytes)));

    Ok(ImageMetadata {
        width,
        height,
        exif_available: exif_fields.is_some(),
        exif_fields: exif_fields.unwrap_or_default(),
    })
}

fn read_exif<R: std::io::BufRead + std::io::Seek>(reader: R) -> Option<BTreeMap<String, String>> {
    let exif = exif::Reader::new()
        .read_from_container(&mut std::io::BufReader::new(reader))
        .ok()?;
    let mut fields = BTreeMap::new();
    for field in exif.fields() {
        fields.insert(
            format!("{:?}", field.tag),
            field.display_value().with_unit(&exif).to_string(),
        );
    }
    Some(fields)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn png_fixture() -> Vec<u8> {
        let image = image::RgbImage::from_pixel(12, 7, image::Rgb([24, 48, 96]));
        let mut bytes = Cursor::new(Vec::new());
        image::DynamicImage::ImageRgb8(image)
            .write_to(&mut bytes, image::ImageFormat::Png)
            .expect("PNG fixture should encode");
        bytes.into_inner()
    }

    #[test]
    fn extracts_dimensions_without_exif() {
        let metadata = extract_metadata_from_bytes(&png_fixture()).expect("valid PNG");
        assert_eq!((metadata.width, metadata.height), (12, 7));
        assert!(!metadata.exif_available);
        assert!(metadata.exif_fields.is_empty());
    }

    #[test]
    fn extracts_dimensions_from_owned_file() {
        let bytes = png_fixture();
        let path = std::env::temp_dir().join(format!(
            "visual-metadata-{}-{}.png",
            std::process::id(),
            bytes.len()
        ));
        std::fs::write(&path, bytes).expect("fixture should be written");
        let metadata = extract_metadata(&path).expect("file metadata should be readable");
        let _ = std::fs::remove_file(path);
        assert_eq!((metadata.width, metadata.height), (12, 7));
    }

    #[test]
    fn rejects_truncated_image_data() {
        assert!(extract_metadata_from_bytes(&[0x89, b'P', b'N', b'G']).is_err());
    }
}
