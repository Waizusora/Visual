//! Native image engine for Visual.
//!
//! The JNI boundary and decoder pipeline are added in later implementation stages.
//! Keep this crate dependency-light until each decoder and metadata dependency has
//! passed release, license, ABI, and compatibility audits.

#![deny(unsafe_op_in_unsafe_fn)]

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
