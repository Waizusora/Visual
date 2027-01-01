//! Native image engine for Visual.
//!
//! This crate owns image inspection and thumbnail generation. Android/JNI integration
//! is intentionally kept at a narrow boundary so native routines remain testable.

#![deny(unsafe_op_in_unsafe_fn)]

mod jni_bridge;
mod jpeg_metadata;
mod metadata;
mod metadata_extensions;
mod thumbnail;

pub use jpeg_metadata::{
    JpegContainerMetadata, JpegMetadataError, extract_jpeg_container_metadata,
};
pub use metadata::{
    ImageMetadata, MetadataError, extract_metadata, extract_metadata_from_bytes,
    extract_metadata_from_file,
};
pub use metadata_extensions::{
    IccProfileMetadata, IptcDataset, IptcIimMetadata, MetadataExtensionError, XmpMetadata,
    inspect_icc_profile, parse_iptc_iim, parse_xmp_packet,
};
pub use thumbnail::{ThumbnailError, generate_thumbnail, generate_thumbnail_from_bytes};

/// Returns the native engine's bootstrap version.
pub fn engine_version() -> &'static str {
    env!("CARGO_PKG_VERSION")
}

#[cfg(test)]
mod tests {
    use super::engine_version;

    #[test]
    fn exposes_package_version() {
        assert_eq!(engine_version(), "0.1.0");
    }
}
