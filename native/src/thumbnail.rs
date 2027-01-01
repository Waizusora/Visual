//! Bounded-output thumbnail generation.
//!
//! The source bytes are only read and decoded; the original file is never opened
//! for writing. The caller owns persistence and cache invalidation.

use std::io::Cursor;

use image::{DynamicImage, ImageFormat, ImageReader};
use thiserror::Error;

const MAX_THUMBNAIL_EDGE: u32 = 4096;

/// Errors returned by thumbnail generation.
#[derive(Debug, Error)]
pub enum ThumbnailError {
    #[error("thumbnail edge must be between 1 and {MAX_THUMBNAIL_EDGE} pixels")]
    InvalidSize,
    #[error("I/O error while reading image: {0}")]
    Io(#[from] std::io::Error),
    #[error("unsupported or invalid image data: {0}")]
    Decode(#[from] image::ImageError),
}

/// Decodes an image file and returns a WebP thumbnail bounded by max_edge.
pub fn generate_thumbnail(
    path: impl AsRef<std::path::Path>,
    max_edge: u32,
) -> Result<Vec<u8>, ThumbnailError> {
    validate_edge(max_edge)?;
    let decoded = ImageReader::open(path)?
        .with_guessed_format()?
        .decode()?;
    encode_thumbnail(decoded, max_edge)
}

/// Byte-slice variant used by JNI callers with an already-opened descriptor.
pub fn generate_thumbnail_from_bytes(
    bytes: &[u8],
    max_edge: u32,
) -> Result<Vec<u8>, ThumbnailError> {
    validate_edge(max_edge)?;
    let decoded = ImageReader::new(Cursor::new(bytes))
        .with_guessed_format()?
        .decode()?;
    encode_thumbnail(decoded, max_edge)
}

fn validate_edge(max_edge: u32) -> Result<(), ThumbnailError> {
    if max_edge == 0 || max_edge > MAX_THUMBNAIL_EDGE {
        return Err(ThumbnailError::InvalidSize);
    }
    Ok(())
}

fn encode_thumbnail(image: DynamicImage, max_edge: u32) -> Result<Vec<u8>, ThumbnailError> {
    let thumbnail = image.thumbnail(max_edge, max_edge);
    let mut output = Cursor::new(Vec::new());
    thumbnail.write_to(&mut output, ImageFormat::WebP)?;
    Ok(output.into_inner())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn png_fixture() -> Vec<u8> {
        let image = image::RgbImage::from_pixel(40, 20, image::Rgb([120, 80, 40]));
        let mut bytes = Cursor::new(Vec::new());
        DynamicImage::ImageRgb8(image)
            .write_to(&mut bytes, ImageFormat::Png)
            .expect("PNG fixture should encode");
        bytes.into_inner()
    }

    #[test]
    fn generates_webp_with_bounded_dimensions() {
        let thumbnail = generate_thumbnail_from_bytes(&png_fixture(), 10)
            .expect("thumbnail should be generated");
        let decoded = ImageReader::new(Cursor::new(thumbnail))
            .with_guessed_format()
            .expect("WebP format should be detected")
            .decode()
            .expect("WebP should decode");
        assert_eq!((decoded.width(), decoded.height()), (10, 5));
    }

    #[test]
    fn rejects_invalid_thumbnail_sizes() {
        assert!(matches!(
            generate_thumbnail_from_bytes(&png_fixture(), 0),
            Err(ThumbnailError::InvalidSize)
        ));
        assert!(matches!(
            generate_thumbnail_from_bytes(&png_fixture(), MAX_THUMBNAIL_EDGE + 1),
            Err(ThumbnailError::InvalidSize)
        ));
    }
}
