# app/libs

Tidak ada di Maven, pustaka yang dirilis dengan versi tetap di repositori. Saat mengganti versi, perbarui nilai validasi di sini dan `licenses/THIRD_PARTY_NOTICES.md`.

| File | Sumber | SHA-256 | Ukuran |
|---|---|---|---|
| `sherpa-onnx-2.0.3-static.aar` | https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.3/sherpa-onnx-static-link-onnxruntime-2.0.3.aar(nama file asli `sherpa-onnx-static-link-onnxruntime-2.0.3.aar`, tidak dimodifikasi) | `7744a3a8f08f017d59c2d8ed8d9b700345561f5abe9f4e06dc6eaef3a0b977b4` | 39,999,115 B |

sherpa-onnx AAR berisi library asli untuk empat arsitektur, `packaging.jniLibs.excludes` di `app/build.gradle.kts` hanya menyisakan `arm64-v8a`.

Periksa:`shasum -a 256 app/libs/sherpa-onnx-2.0.3-static.aar`
