//! Narrow JNI adapter for EXIF metadata extraction.
//!
//! The Android caller duplicates its file descriptor and transfers ownership of
//! that duplicate to this function. Rust closes it when extraction completes.

use std::fs::File;
use std::os::fd::{FromRawFd, OwnedFd};

use jni::EnvUnowned;
use jni::objects::{JClass, JString};

use crate::metadata::extract_metadata_from_file;

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_waizusora_visual_storage_NativeImageMetadataBridge_nativeExtractMetadata<
    'caller,
>(
    mut unowned_env: EnvUnowned<'caller>,
    _class: JClass<'caller>,
    owned_file_descriptor: jni::sys::jint,
) -> JString<'caller> {
    let outcome = unowned_env.with_env(|env| {
        let json = if owned_file_descriptor < 0 {
            error_json("invalid_owned_file_descriptor")
        } else {
            // SAFETY: Kotlin passes only a descriptor returned by
            // ParcelFileDescriptor.detachFd(); ownership is transferred to Rust.
            let owned_fd = unsafe { OwnedFd::from_raw_fd(owned_file_descriptor) };
            let file = File::from(owned_fd);
            match extract_metadata_from_file(file) {
                Ok(metadata) => metadata_json(&metadata),
                Err(error) => error_json(&error.to_string()),
            }
        };
        JString::from_str(env, json)
    });

    outcome.resolve::<jni::errors::ThrowRuntimeExAndDefault>()
}

fn metadata_json(metadata: &crate::metadata::ImageMetadata) -> String {
    let fields = metadata
        .exif_fields
        .iter()
        .map(|(key, value)| format!("{}:{}", json_string(key), json_string(value)))
        .collect::<Vec<_>>()
        .join(",");

    format!(
        "{{\"width\":{},\"height\":{},\"exifAvailable\":{},\"exifFields\":{{{}}}}}",
        metadata.width, metadata.height, metadata.exif_available, fields
    )
}

fn error_json(message: &str) -> String {
    format!("{{\"error\":{}}}", json_string(message))
}

fn json_string(value: &str) -> String {
    let mut output = String::with_capacity(value.len() + 2);
    output.push('"');
    for character in value.chars() {
        match character {
            '"' => output.push_str("\\\""),
            '\\' => output.push_str("\\\\"),
            '\n' => output.push_str("\\n"),
            '\r' => output.push_str("\\r"),
            '\t' => output.push_str("\\t"),
            character if character <= '\u{1f}' => {
                output.push_str(&format!("\\u{:04x}", character as u32));
            }
            character => output.push(character),
        }
    }
    output.push('"');
    output
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn json_string_escapes_quotes_slashes_and_control_characters() {
        assert_eq!(
            json_string("camera \"A\"\\body\nline"),
            "\"camera \\\"A\\\"\\\\body\\nline\""
        );
    }
}
