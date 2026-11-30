# MIKA CAPABILITY MAP — Hasil Bedah Total repo wangzan101/Mika

> Hasil investigasi mendalam (bukan sekadar README): repo di-clone utuh (307 MB, 4.733 file),
> 5 sesi bedah kode paralel menelusuri 25+ paket di `core/` + `app/` + `docs/` + `openspec/`.
> Semua path di bawah terverifikasi langsung ke file kode aslinya.
> Clone tersimpan di `/tmp/mika` (bisa di-clone ulang kapan saja).

---

## 0. Angka Pembuka: Ini Bukan "AI Chat App"

| Paket core | Jml file | Isi |
|---|---|---|
| `cap/` | 109 | Lapisan kapabilitas perangkat (phone/web/sandbox/audio/image/video/root/mcp/wechat/devicefiles) |
| `screen/` | 68 | Virtual display, pembacaan UI, vision locate, screen map |
| `model/` | 56 | 4 adaptor protokol LLM, keypool, failover, OAuth |
| `agent/` | 55 | Agent loop, kompresi konteks, verifikasi jawaban |
| `learn/` | 43 | Memori, skill, knowledge, teach-by-demo, route replay |
| `proactive/` | 31 | Triage notifikasi, digest piramida, budget harian |
| `run/` | 30 | Run record JSONL, inbox steer, recovery |
| `device/` | 30 | Stack adb dari nol (pairing TLS+SPAKE2, helper shell) |
| `tool/` | 21 | Registry tool, dispatcher, validasi args |
| Lainnya | ~90 | safety, remote, export, search, workspace, trigger, mcp, calls, prompt, frontdesk, eval, selfcheck |

Ditambah: sandbox Linux proot (rootfs Alpine+Python+Node **dibundel di APK**), browser internal
berbasis CDP/WebView, 4 companion (CLI Python, relay Go, feishu connector), sistem plugin,
openspec (spesifikasi fitur per perubahan), eval harness on-device.

---

## 1. AGENT BRAIN (core/agent/, tool/, run/, prompt/, frontdesk/)

### 1.1 Agent loop — `agent/AgentLoop.kt` (889 baris)
- Loop: model call → tool call → observasi → loop. **Balasan tanpa tool call = jawaban final**;
  teks yang menyertai tool call = narasi progres.
- `DEFAULT_MAX_STEPS = 60`, `UNLIMITED_STEPS` untuk task normal (batas step hanya untuk eval/subtask).
- Split ke extension files: `AgentLoopPrep.kt` (persiapan+injeksi knowledge),
  `AgentLoopFinish.kt` (interupsi, konklusi, final turn), `AgentLoopBatch.kt` (do_steps batch).
- **Steering mid-run** (`run/RunInbox.kt` + `run/SteerSignal.kt`): interupsi user di-turunkan
  jadi pesan user sungguhan dengan marker `<user_interjection>`. Model call **di-race** dengan
  channel steer: `select { pending.onAwait; redirects.onReceive { pending.cancelAndJoin(); null } }`
  → request LLM yang sedang jalan dibatalkan, teks yang sudah ter-stream disimpan sebagai pesan
  assistant, steer diproses. Tools `yieldsToSteer` bisa dipotong (`SKIPPED_FOR_NEW_MESSAGE`);
  aksi yang sudah mulai SELALU selesai.
- **Intent gate** (`agent/IntentGate.kt`): sebelum tool call pertama, model murah klasifikasi
  `DISCUSS / READ / ACT`. Kalau user cuma nanya → tool call dibuang, model dijawab langsung tanpa
  operasi. Mencegah "boleh cek X?" memicu aksi nyata.
- **Checklist protocol** `<task_progress>{criteria, confirmed, metric}` — blok JSON di dalam balasan
  biasa (bukan tool): step pertama daftar kriteria, tiap hasil mengonfirmasi id + bukti.
  Di-strip dari UI (juga dari stream preview, termasuk tag setengah terbuka). Task selesai otomatis
  saat semua kriteria terkonfirmasi.
- **Verifikasi jawaban** (`agent/AnswerReview.kt` + `safety/verify/Grounding.kt` 533 baris):
  angka/kutipan/tanggal di jawaban WAJIB ada di evidence ledger (log semua yang dibaca task);
  tidak cocok → dikembalikan ke model sekali, tetap gagal → ditandai "unconfirmed".
  Sumber dilampirkan oleh KODE dari ledger, model tidak pernah mengutip sumbernya sendiri.
- **Deteksi tool-call bocor** (`agent/LeakedToolCall.kt`): model yang mengeluarkan markup
  `<function=`/`[TOOL_CALLS]` sebagai teks → dipulihkan jadi tool call asli atau di-strip.
- **Pemeriksa bahasa** (`agent/ReplyLanguage.kt`): hitung skrip Unicode tanpa LLM; jawaban yang
  bukan bahasa user → ditegur sekali.
- `frontdesk/DeskBrain.kt`: otak voice/chat — riwayat bergulir 40 pesan, streaming ke conflation
  channel, speaker menghitung delta `full.substring(spoken)`, reset `spoken=0` saat failover
  restart stream. **Catatan background di-inject SETELAH riwayat sebagai trailing note `uncached`**
  supaya prefix prompt tetap byte-stable (prompt-cache friendly).

### 1.2 Tool system — `tool/AgentTool.kt`, `ToolRegistry.kt`, `ToolDispatcher.kt` (501 baris)
- Tool = `ToolDef` (nama/deskripsi/props → JSON schema otomatis `additionalProperties:false`) +
  metadata deklaratif: `verb` (enum ~100 kata kerja — semua penilaian cek verb, bukan nama),
  `risk: Read/Write/External`, `capability`, `batchable`, `yieldsToSteer`, `entry` (folding)...
- **Parameter `reason` otomatis ditambahkan ke SEMUA tool**: "catatan singkat sebagai label step" —
  gratis memberi label step natural untuk UI/voice.
- **Two-layer folding** (`tool/ToolGroups.kt`): tool jarang dipublikasikan cuma sebagai "entry tool"
  berdeskripsi pendek; panggilan pertama membuka grup penuh. Prefix request tidak rusak (cache).
- **1 tool call per reply dieksekusi**; sibling call dibalas `parallel_tool_call_skipped` supaya
  pairing call/result valid di semua provider.
- Hasil tool panjang di-clip head+tail (`tool/OutputClip.clip(head=4000, tail=12000)`).
- Hasil observasi lama DIKOMPRESI bukan dihapus (`agent/HistoryPruner.kt`): state layar basi diganti
  `"(screen read earlier, omitted; read it again if needed)"`, field ok/error tetap disimpan.

### 1.3 Prompt as resource — `core/src/main/resources/prompts/`
- SEMUA teks model-facing ada di file, berlapis dengan kontrak terdokumentasi (`prompts/README.md`):
  P0 identity (19 baris) → P1 principles (201 baris) → persona layer → P2 capability sections
  (gated `<!-- needs: tool_name -->`) → P3 120 file deskripsi tool → feedback keys → 27 role prompts
  (sub-model: verifier, intent_gate, memory_extract, skill_draft, stop_summary...).
- `prompt/PromptVersion.kt`: SHA-256 dari system prompt + tool list → dicatat per run.
  Golden-file test membekukan seluruh teks model-visible.
- **Envelope konteks**: semua konteks non-user dibungkus
  `<context kind="app_knowledge" source="…" trust="referensi; bisa usang; yang dibaca sekarang menang">…</context>`
  di dalam pesan role user. Benteng utama anti prompt-injection + anti "memori dianggap fakta baru".
- Persona di-hardened: escape tag mirip `<persona>` (termasuk yang diselip zero-width chars),
  strip bidi controls, clip 3000 token, persona TIDAK BOLEH mengubah aturan safety/otorisasi.

### 1.4 Run persistence — `run/record/RunEvent.kt` (340 baris, ~25 event JSONL)
- `task_started / model_reply / tool_result / state / criteria / task_ended ...` → satu file
  `events.jsonl` per run + `run.json` ringkasan + media PNG.
- `run/record/Redactor.kt`: mask `sk-…`, Bearer, password-field input SEBELUM tulis ke disk.
- Stop → `agent/StopSummary.kt` (483 baris): baca ulang event, model kecil menulis ringkasan
  "sudah berhenti. sebelum berhenti: …". **"Continue" = run BARU** yang membaca ringkasan itu —
  tidak pernah resume dari tengah ("screen state tidak bisa dikembalikan").
- Crash → `RunRecovery.kt` menandai run yang belum selesai jadi Interrupted, hasil selesai-tapi-
  belum-terkirim dikirim via Outbox (ledger Pending/Attempting/Delivered/Uncertain — uncertain
  tidak pernah auto-retry untuk mencegah duplikat).
- Metrik per run: `RunMetrics.kt` murni-fungsi (totalMs, modelCalls, token, first feedback).

### 1.5 Frontdesk ("resepsionis") — `frontdesk/`
- **Front desk menerima, back office mengerjakan**: chat utama selalu responsif; task background
  jalan di belakang. `FrontDesk.kt` mengklasifikasi TaskState → DeskEvent (Started/Progress/
  NeedsAnswer/NeedsAction/Succeeded/Failed), melaporkan SATU per SATU ke surface aktif.
- `ReportPolicy.kt`: progres di-diamkan 90 detik per task (anti nagging); ending selalu dilaporkan.
- `DeskTools.kt`: `dispatch_task / add_to_task / answer_task / cancel_task` — semua WAJIB mengutip
  kalimat user verbatim; executor **memverifikasi kutipan benar-benar ada di ucapan user** dan
  meneruskan kalimat asli utuh (anti distorsi: "jangan hapus foto itu" tidak bisa jadi "hapus foto itu").
- Prompt voice `SPOKEN_STYLE`: "setiap kata yang kamu tulis dibacakan... tanpa markdown/list/emoji".

---

## 2. KONTROL PERANGKAT (core/screen/, device/, action/, calls/, app/shell/)

### 2.1 Transport — adb wireless debugging + helper shell-uid (INI RAHASIA UTAMANYA)

> CATATAN MERGING: bagian ini **satu-satunya kepala besar Mika yang TIDAK dibawa ke anztdroid**
> (keputusan Pak — lihat Tier C3 & `MERGING-PLAN.md` §3). Tetap didokumentasikan sebagai
> arsip referensi arsitektur, bukan target penerapan.

**Stack adb ditulis dari nol dalam Kotlin** (tanpa binary adb, tanpa library eksternal):
- `device/adb/AdbConnection.kt` — framing CNXN→STLS→TLS1.3→CNXN, stream multiplexed OPEN/OKAY/WRTE.
- `AdbPairing.kt` + `Spake2.kt` + `PairingAuth.kt` + `AdbTls.kt` — pairing wizard 6 digit
  (TLS 1.3 + keying-material export `"adb-label\0"` + SPAKE2), ~1.2 kLOC, self-contained.
- `AdbIdentity.kt` — RSA-2048 + X.509 self-signed (CN=Mika), private key dibungkus AES-GCM
  Android-Keystore (`WrappedKeyFile`).
- `AdbHosts.kt` — **adb hanya boleh connect ke diri sendiri** (loopback/NIC sendiri, tolak DNS).
- `AdbConnectPort.kt` — port discovery: cache → system property → mDNS `_adb-tls-connect._tcp`
  → scan port lokal → manual. Auto-re-enable wireless debugging via WRITE_SECURE_SETTINGS yang
  di-grant ke diri sendiri lewat helper (`WirelessDebuggingAutoOn.kt`, stop setelah 3x, backoff).

**Helper process** (aktuator sesungguhnya) — dijalankan sebagai uid shell 2000 via `app_process`:
- `app/shell/HelperMain.kt` → verifikasi signature APK sendiri → menyerahkan Binder `IMikaShell.aidl`
  (60+ method: createDisplay, startApp, injectKey/Tap/Stroke/AsciiText, moveTask, setClipText,
  wakeDevice, openCallAudio PCM16 pipe...) ke app Mika via `HelperHandoffProvider`.
- Nonce 32-byte via stdin (bukan command line), TTL 30 s, constant-time compare (`HelperHandoff.kt`).
- Helper bisa **menghidupkan ulang Mika** yang dibunuh sistem (`HelperRestore.kt`).
- Transport alternatif: USB start-script, root (`su 2000 -c`), **Shizuku** (`ShizukuTransport.kt`).
- State machine koneksi `BuiltinShell.kt`/`BuiltinShellEngine.kt`: 20 alasan gagal + backoff eksponensial.

### 2.2 Virtual display — trik "layar tersembunyi"
- Helper membuat **VirtualDisplay** flag `PUBLIC|OWN_CONTENT_ONLY|SUPPORTS_TOUCH|...` + API 34+
  `OWN_FOCUS|STEAL_TOP_FOCUS_DISABLED` (Android 14+: punya fokus sendiri, tidak mengganggu ketikan user).
- Surface = **ImageReader di proses Mika** (`app/cap/phone/display/AgentDisplay.kt`), throttle ≤10 fps.
- Injection: `InputManager(Global).injectInputEvent` dengan `setDisplayId` (API 33+ overload
  targeted-to-uid); fallback terakhir `input -d <displayId>`.
- TIDAK pakai uiautomator dump; tree UI dari **AccessibilityService windowsOnAllDisplays** API 30+,
  traversal depth 80, min 5px, FNV-hash per node untuk deteksi perubahan (`a11y/ScreenReader.kt`).
- OCR bundel di APK untuk UI custom-drawn (`PhoneOcr.kt`), vision model locate tombol (`@vN`,
  verifikasi aHash setelah tap).
- **Screen map** (`screen/map/`): graf halaman per-app dipelajari deterministik dari run record —
  node = SHA-256(app+signature skeleton) → BFS path → di-inject bareng APP.md (openspec feat-screen-map).

### 2.3 Safety & handover
- Single chokepoint: `action/ActionExecutor.kt` — guard → gate lock-screen/takeover →
  deteksi irreversibility pada layar POST-gate → eksekusi → post-guard (circuit breaker).
- `safety/gate/IrreversibleDetector.kt` (654 baris): leksikon pay/delete/order/send/submit multi-bahasa,
  deteksi sheet pembayaran, red packet, context jumlah-harus-dibayar.
- `ConfirmationGate.kt`: grant one-shot TERIKAT ke request yang dideklarasikan (app sama, target
  terlihat, teks yang diketik = yang diapprove, nominal = total di layar; expired 3 step).
  **"pay" TIDAK PERNAH di-approve model** → handover ke user.
- Handover: `takeover/Takeover.kt` — task dipindah ke layar utama via moveTask, user selesai,
  "Done" → pindah balik → agent re-read layar sebelum lanjut.
- User menyentuh layar → `ScreenAccessibility.mainInteractionCount` terdeteksi → aksi dibatalkan.

### 2.4 Self-check 12 tes kompatibilitas — `selfcheck/SelfCheck.kt`
DEVICE → PERMISSIONS → HELPER → VIRTUAL_DISPLAY → APP_LAUNCH → SCREEN_READING → ACTIONS
(tap/type EN+CN/scroll/back, dibaca balik & diverifikasi) → STAYS_ALIVE (15 s) → MAIN_SCREEN
(layar utama tidak pernah berubah) → BROWSER → SANDBOX → APP_COPIES.

---

## 3. PROVIDER MODEL, KEYPOOL, OAUTH (core/model/, net/) — SOLUSI UNTUK BUG anztdroid

### 3.1 Abstraksi provider
- `model/ChatModel.kt`: interface `ChatModel` + `StreamingChatModel` (callback `onText` menerima
  teks full-so-far, bukan delta).
- `model/InferenceRequest.kt`: enum protokol `Chat (openai_compatible) / Responses / Anthropic / Gemini`
  + parser usage per-protokol (`usage / response.usage / message.usage / usageMetadata`).
- 4 adaptor stateless: `OpenAiCompatModel.kt` (Bearer), `GeminiModel.kt` (header `x-goog-api-key`,
  endpoint `:streamGenerateContent?alt=sse`), `AnthropicModel.kt` (x-api-key + version), `ResponsesModel.kt`.
- Model catalog DI-FETCH bukan statis (`ModelCatalog.kt`): `GET /models` memahami bentukan
  OpenRouter `architecture.input_modalities`, `supported_parameters`, `context_length`; Anthropic
  paginasi `after_id`; Gemini paginasi `pageToken` (filter `generateContent`).
- Verifikasi provider **by probe**: buat adapter nyata + tool `get_time`, assert tool call balik
  (`ProviderStore.probe`, max_tokens 1024) → ToolCalled/NoToolCall/Failed.

### 3.2 Skema pesan netral provider — KUNCI RIWAYAT TIDAK HILANG SAAT GANTI PROVIDER
- `model/Messages.kt`: `Part = Text | Image | ToolCall(id,name,argsJson,opaque) | ToolResult | Thinking(text,opaque)`.
- **`opaque` = data replay private adaptor**: Gemini `thoughtSignature` disimpan di
  `ToolCall.opaque`; thinking bertanda tangan Anthropic di `Thinking.opaque`; encrypted reasoning
  OpenAI Responses idem. Adapter lain MENGABAIKAN field asing.
- `agent/ModelCaller.viewFor()` + `ModelPool.stripForeignPrivate()`: sebelum kirim, Thinking dan
  opaque milik model LAIN dihapus → ganti provider/model mid-konversasi selalu valid.
- Gemini tanpa call ID → disintesis `"gemini-<n>-<name>"` + map callId→name; replay tanpa signature
  → placeholder Google `skip_thought_signature_validator`.
- Penyimpanan: **satu file JSON per konversasi** (`app/chat/ConversationStore.kt`), atomic write,
  file korup di-quarantine bukan ditimpa. TIDAK ADA field provider di store.

### 3.3 KEYPOOL — mesin 4 lapis (jawaban atas 429/RESOURCE_EXHAUSTED)
1. **`model/KeyPoolManager.kt`** (pure JVM, ~300 LOC):
   `KeyStatus = Active / RateLimited(resetAt) / Exhausted`.
   Parse multi-key (delimiter `, ; \n`, sanitasi zero-width/BOM), rotasi round-robin AtomicInteger,
   `markRateLimited(key, retryAfterMs)` → unfreeze otomatis saat `getActiveKey`,
   `markExhausted` = TERMINAL (hanya reset manual), `markRejected`: **429→cooldown, 401/403→exhausted**.
   Register ulang dengan list identik = no-op (rotasi+cooldown terjaga).
2. **`model/KeyRotation.kt`**: rotasi DI DALAM satu call logis — tiap key dicoba sekali,
   walk attempted-set anti-loop; sub-50ms swap; retry mid-stream membangun ulang parser.
3. **`net/RateLimitGovernor.kt`**: jendela 429 process-wide per model name — deadline absolut di
   monotonic clock; `awaitClear()` menahan SEMUA task konkuren berbagi satu window; backoff
   eksponensial 1s→60s cap; 2xx reset.
4. **`agent/Failover.kt` + `RetryPolicy.kt`**: transient = {RateLimited, Network, StreamCut, Server(5xx),
   Proxy Unreachable}; max 3 retry, backoff 1s→8s + jitter 50%, honor Retry-After clamp [1s,30s],
   **budget tunggu total 5 menit per task**. Ganti model langsung untuk Auth/Quota/ModelNotFound/
   ToolsUnsupported/RateLimited/Network/StreamCut/Server; TIDAK ganti untuk ContentRefused/ContextTooLong;
   DailyBudget hanya ganti ke provider BERBEDA. Rantai mati → `ModelError.ChainFailed` berisi semua error.

**Pelajaran dari bug Mika sendiri** (openspec/changes/fix-keypool-auth-exhaustion):
PR #747 membuat `markExhausted` tapi TIDAK ADA caller produksi — key mati di-freeze 60s, hidup lagi,
dipilih lagi, 401 lagi, loop tak berujung. Fix: callback `onKeyRejected(key, retryAfterMs, status)`
TIGA argumen + policy di wiring bukan di adapter. **Jangan pernah ship API exhaustion tanpa wiring.**

### 3.4 Gemini debugging checklist (penyebab klasik "key masuk tapi tidak ada output")
1. Auth pakai header `x-goog-api-key: <key>` — BUKAN `?key=` query, BUKAN Bearer. Key salah =
   **400** dengan body `API_KEY_INVALID` (bukan 401).
2. 429 dikirim sebagai `error.status = "RESOURCE_EXHAUSTED"`; hint retry ADA DI DALAM MESSAGE
   ("...try again in 23s") → regex `(?:try again in|retry after|wait)\s+(\d+)\s*(s|sec|second)`.
3. `promptFeedback.blockReason` (SAFETY/RECITATION) → tolak, jangan balas string kosong.
   `candidates` hilang → `BadResponse`, bukan "".
4. **Stream Gemini tidak punya `[DONE]`** — terminator = frame dengan `finishReason`; frame usage
   terakhir masih harus dikonsumsi. Salah tangani EOF = output hilang diam-diam.
5. Tool schema: Gemini 400 untuk `additionalProperties/$schema/$ref/oneOf` → butuh sanitizer
   (`GeminiModel.sanitize`, baris 116-242: strip semua, `type:["x","null"]`→`nullable`, const→enum,
   tool tanpa properti = TANPA field parameters).
6. Keep-alive comment SSE (OpenRouter melakukan ini) dihitung sebagai data oleh socket timeout →
   `SseStallWatch` melacak `data:` terakhir, timeout 2× read timeout.

### 3.5 OAuth / sign-in akun
- ChatGPT: OAuth code+PKCE, dynamic client registration `dynamic_agent_client`, JWKS RS256 verify,
  refresh 5 menit sebelum expiry (mutex) (`model/chatgpt/ChatGptAuth.kt`).
- xAI: OAuth Device Code + host allow-listing (`auth.x.ai` wajib https) (`model/oauth/XaiAuth.kt`).
- **OpenRouter: OAuth PKCE yang menukar code → API key** milik user berlabel "Mika"
  (`POST /api/v1/auth/keys`) → key dipakai persis seperti key manual (`model/oauth/OpenRouterAuth.kt`).
  Preset OpenRouter = OpenAiCompat biasa di `https://openrouter.ai/api/v1` (`ProviderPresets.kt:90`).
- Shared loopback callback server: bind 127.0.0.1 saja, path `/auth/callback`, jawab browser
  SETELAH langkah finish selesai (`model/oauth/LoopbackCallback.kt`).
- Keystore: semua key AES-GCM alias `mika-provider-keys` (`KeyCipher.kt`); `ApiKeyText.kt`
  menolak karakter header-illegal SEBELUM OkHttp (mencegah key bocor ke log via exception).

### 3.6 Jaringan
- OkHttp 4.12, `enqueue` + `suspendCancellableCoroutine` (cancel ⇒ `call.cancel()`).
- Read timeout 120 s (inference) / 30 s (listing); per-model override sharing connection pool.
- Proxy http/https/socks5/socks5h + auth; **localhost/LAN selalu bypass**; bypass CGNAT 100.64/10.
- `network_security_config.xml`: `cleartextTrafficPermitted=true` + trust system **DAN user CA**
  (sengaja tanpa TLS pinning — supaya endpoint self-host dengan CA perusahaan bisa jalan).
- `LeakedToolMarkup.kt`: memulihkan tool call yang model (DeepSeek/Qwen) buang sebagai teks.

---

## 4. MEMORI, SKILL, KNOWLEDGE, PERSONA, SAFETY (core/learn/, personal/, safety/)

### 4.1 Memori — `learn/memory/` (12 file)
- Schema `MemoryItem(id, kind: fact|preference|procedure, content ≤200 chars, keywords ≤8,
  source{type: user_said|manual|inferred, quote VERBATIM}, pinned, useCount, replaces)`; cap 500.
- **Gerbang provenance (bukan percaya prompt)**: `memory_save` HANYA lolos kalau `quote`
  benar-benar substring dari ucapan user run ini (`UserUtterances.containsMemoryQuote`);
  spesifik yang tidak user katakan → ditolak `content_not_from_user` atau disimpan sebagai
  `inferred` (fitur terpisah, default off).
- Ekstraksi post-run: 1 call model murah TANPA tool (`MemoryExtractor.kt` + prompt
  `roles/memory_extract.md`) → JSON ops (add/update/forget, max 5) → **semua op divalidasi ulang
  di kode**; skip total kalau task membaca web/notifikasi (ucapan = balasan ke pihak ketiga);
  "kali ini/saat ini" memblokir update (regex ONE_OFF).
- **Profile pemilik TERPISAH** — `ProfileStore.kt` (~65 baris): 20 kalimat ≤160 char, satu file
  terenkripsi, `replace(segment,new)` menemukan substring unik, entri lama jadi `superseded`
  (tidak pernah dihapus). Render: "Profil user (referensi; yang user katakan sekarang menang)".
  → INI TEMPLATE PERSIS untuk "kalibrasi pemilik" anztdroid.
- Retrieval: **Mode Auto** — injeksi SEMUA kalau ≤4000 token (prefix stabil = cache hit),
  fallback BM25 lokal k1=1.2 b=0.75 dengan tokenizer bigram-CJK (`MemoryIndex.kt`).
  Untuk <100 memori tidak perlu kode retrieval sama sekali.
- Storage: `EncryptedMemoryFile.kt` — AES-GCM Android-Keystore alias `mika-memory`, atomic
  temp+rename, file korup → QUARANTINE (moveAside) + tolak menulis (mencegah wipe katastrofik).
- Task memory lintas sesi: 4 file, direkam murni-fungsi tanpa model (≤60 step), cap 200,
  tool 3-lapis lazy (index → timeline → step raw).

### 4.2 Skill — "tugas yang selesai jadi skill" (learn/skills/, replay/, teach/)
- Eligibility ketat: task succeeded + ≥5 aksi efektif + tidak ada takeover/interrupsi.
- Draft: 1 call model tanpa tool, input = ActionDigest ter-sanitasi (teks yang diketik →
  `<输入内容>`, URL → host saja); **redaksi nilai privat sebelum & sesudah model**
  (`SkillRedactor.scrubNumbers` — digit → `<参数>`).
- Validator `SkillDrafter.validate`: front matter legal + PERSIS 5 bagian
  (masuk/langkah/jebakan/ukuran-selesai/kapan-berhenti-serahkan-ke-user) ≤4000 char,
  nama tool yang disebut harus benar-benar ada.
- Siklus hidup: draft → **pending sampai user approve** → trial → verified → **auto-suspend
  setelah 2 dari 3 terakhir gagal** (`SkillOutcomes.kt`); outcome hanya dihitung kalau skill
  benar-benar DIIKUTI (aksi sukses SETELAH skill_read, di app yang dideklarasikan) — bukan sekadar dibaca.
- Format SKILL.md sama untuk skill bundel & personal; ada skill-bundel tentang menulis skill.

### 4.3 Knowledge app/situs — `learn/knowledge/` + `resources/knowledge/`
- 49 APP.md + 31 SITE.md (Alipay, Amazon, WeChat, Spotify, Uber, Gmail...), format front matter
  (`packages/domains/aliases/open/mode/pace`) + bagian faktual (apa itu / UI / fungsi / alur umum /
  fenomena yang diketahui). **Faktum saja, TANPA aturan perilaku** (aturan = lapisan approval).
- Seleksi deterministik: `byPackage(pkg)` saat model membuka app (AgentLoop.kt:826),
  `byDomain(host)` most-specific-wins (`SiteMatch.kt`), `matchTask()` di awal task.
- Catatan user: `NOTES.md` per app; catatan yang dipelajari sendiri: Draft→Trial→Verified,
  ≤12 bullet ≤1500 char, arsip setelah 2 trial gagal (anti "memorisasi run yang buruk").

### 4.4 Persona — `prompt/PersonaPrompt.kt` + `PersonaStore.kt`
- Pilihan fix (crisp/warm/playful; emoji/panjang/progres 3 tingkat) + body ≤4000 char; 20 persona;
  nickname ≤16 codepoint di-sanitasi; layer.md menyatakan persona TIDAK BISA mengotorisasi apa pun.

### 4.5 Mode Ask/Autonomous — `action/ConfirmDecision.kt` + docs/modes
- Ask (default): HANYA pengeluaran uang yang dikonfirmasi (order/submit saat nominal di layar);
  kirim pesan/submit/delete langsung. Unattended (task terjadwal) SKIP step berbayar + lapor.
- `safety/verify/`: EvidenceLedger (semua yang dibaca, cap 30 aksi) → Grounding 533 baris
  (kutipan/angka+unit/tanggal harus ada di ledger) → Verifier model independen opsional.

---

## 5. PROAKTIF, TRIGGER, SANDBOX, REMOTE, MCP, SEARCH, EXPORT

### 5.1 Trigger & jadwal (core/trigger/ + app/task/TriggerRuntime.kt)
- SATU data class `TriggerDefinition` menampung semua bentuk: `nextAtMs`, `intervalMs` (missed
  di-coalesce, satu catch-up saja), `calendarTimes ["08:00","20:00"]` + `calendarDays` + zona
  (DST-safe `nextCalendarAt()`), `reminderText` (dikirim TANPA menyalakan model sama sekali!),
  `conditionGoal` (cek read-only berbahasa natural), `notifyWhen: BecomesMet | EachTimeMet`,
  `cooldownMs`, `baselineValue`, `idleOnly`, `executionWindows`, `preauthorizedCallNumber`.
- **Ledger TriggerWindow Claimed→Dispatched→Delivered/Skipped/Failed/Unknown dipersist SEBELUM
  dispatch** → crash tidak pernah double-run.
- **AlarmManager.setExactAndAllowWhileIdle(RTC_WAKEUP)** (satu alarm selalu menunjuk plan
  terdekat), fallback `setAndAllowWhileIdle` + onboarding izin exact alarm via notifikasi.
- Handoff Doze: `goAsync()` → partial wake lock 60 s (`TriggerHandoffWake`) → foreground service.
- **Dua fase**: run pertama = cek kondisi saja (tool dibatasi `web,sandbox`, output wajib JSON
  `{met, value, evidence}`); parse gagal ≠ tidak-met (Failed, bukan false). Edge vs level trigger,
  cooldown, baseline di-update. Aksi jalan di thread/konversasi asal.
- Tool `schedule_task` CRUD penuh; UI dan model memakai validasi identik (`PlanEditor`).
- Timezone: `syncTimeZone()` → `rezone()` saat TIMEZONE_CHANGED.
- Triage notifikasi (NotificationListener): allow-list per app → filter → dedup watermark →
  deteksi live-update → LLM triage ignore/remember/surface (JSON ketat, anti-injection Untrusted)
  → digest piramida 4 tingkat → semua terenkripsi; consent gate sebelum kirim ke provider;
  budget token harian (200k default, triage 80%).

### 5.2 Sandbox Linux (workspace/, cap/sandbox/, tools/sandbox/)
- **Rootfs dibundel di APK** (bukan didownload): Alpine 3.22 + Python + Node, dibangun
  reproducible (`build-runtime.py` + `sources.lock` SHA-256, tanpa pip run, tanpa network).
- PRoot 5.4 + 4 patch (EXITKILL, seccomp SIGSYS→ENOSYS, arm64 syscall, link2symlink) +
  launcher `libmikarun.so` (1037 baris C): `--timeout` (SIGTERM→SIGKILL, exit 124), `--net off`
  default (seccomp blok socket), `--max-procs`, `--max-file-mb`, `--pty`, PDEATHSIG.
- 6 tool: `run_command` (clip head 4000/tail 12000 + fullOutputPath), `read_file`, `write_file`
  (1 MB), `search_files` (anti-ReDoS deadline, cap 5000 file), `share_file` (quota 20 file/500 MB),
  `run_bundled_script`. Path: hanya `/workspace` writable, TOCTOU-safe (`WorkspaceFileGate`),
  budget 30 menit/task (30/60/120/240), detektor loop gagal (warn 3 / stop 5).

### 5.3 Remote/MCP (core/remote/, mcp/, app/mcp/)
- HTTP + Bearer 32-byte di port 8765; mode off/loopback-USB/Wi-Fi privat; tolak alamat publik;
  Origin header → 403 (anti DNS-rebinding); 5 gagal/menit → lockout 60 s.
- API task: submit/wait/answer/steer/cancel/list + upload 9 file à 200 MiB; payment/confirmation
  tidak pernah auto-approve remote.
- MCP: server (Streamable HTTP, mika_run_task dst + sesi tool perangkat langsung) DAN client
  (HTTP/SSE/Stdio — stdio jalan di sandbox; OAuth; preset terkatalog).
- Companion CLI Python 894 baris stdlib-only; relay Go untuk akses publik (WebSocket outbound).

### 5.4 Search (core/search/)
- Port tunggu `WebSearchHit(title,url,snippet)` MAX 10 + 6 provider enum: **Google grounding**
  (Gemini googleSearch), **You** (endpoint gratis tanpa key 100/hari), Jina, Exa, DeepSeek,
  SearXNG self-host. Tidak ada "custom endpoint" (by design).
- Hasil dibungkus untrusted; gagal → instruksi eksplisit "pakai browser sebagai fallback".

### 5.5 Export (core/export/ + app/backup/)
- Per-konversasi: AST `ExportDocument` (blok dengan id stabil) → backend markdown/json/html,
  zip + manifest SHA-256, redaksi 2 level (Secrets selalu; PII opt-in).
- Backup seluruh app: ZIP tanpa password; SEBELUM export mendekripsi semua secret Keystore
  (key model, memori) → warning "berisi semua secret, jangan diupload"; import re-enkripsi ulang.

### 5.5b Fitur app yang tak terlihat dari README
- **Saved tasks** dengan fill-in fields (kursor = posisi variabel, ≤12 field, nilai diisi tiap run).
- **Checklist tersimpan** dengan versioning (10 versi, diff baris).
- **Multi-step tasks** 2-8 step, template snapshot immutable, auto-advance hanya pada hasil
  sukses terverifikasi; retry menyimpan percobaan lama; pesan "mungkin sudah terkirim" tidak
  pernah dikirim ulang otomatis.
- **AI phone calls**: `MikaInCallService` (IN_CALL_SERVICE_UI=false — dialer sistem tetap tampil),
  audio PCM16 pipe via helper (`openCallAudio`), **OpenAI Realtime** untuk voice call (model
  gpt-realtime, voice marin), auto-answer opsional, ringkasan pasca-call + draft follow-up.
- **Hold to talk**: tahan input chat untuk bicara, lepas = kata masuk composer (tidak terkirim
  sendiri), geser atas = langsung kirim/batal; capsule long-press = bicara dan lepas untuk kirim.
  STT: built-in phone dulu, provider speech model sebagai opsi.
- **Capsule mengambang**: overlay via TYPE_ACCESSIBILITY_OVERLAY (tidak butuh izin
  SYSTEM_ALERT_WINDOW!), double-tap = screenshot layar yang dilihat user + kirim ke chat
  (`AccessibilityService.takeScreenshot` API 30+ — tanpa root).

---

## 6. REKAP: URUTAN MERGING KE anztdroid

> ISTILAH RESMI: proses ini disebut **MERGING** — menggabungkan kemampuan Mika ke anztdroid.
> Catatan status (diperbarui saat versionCode 14 / P53): sebagian besar Tier A sudah ter-merge
> (OpenRouter, kalibrasi pemilik, wizard, chip model aktif di banner, uji per-model, tier izin
> AMAN/BAKU/PENUH + layar konfirmasi). Status lengkap + antrian berikutnya ada di
> `docs/MERGING-PLAN.md` — dokumen itu pemegang status live, tabel di bawah tetap sebagai
> kamus referensi konsep -> sumber Mika.

### Tier A — langsung angkat, effort kecil, dampak besar untuk anztdroid sekarang
| # | Adopsi | Referensi Mika | Untuk anztdroid |
|---|---|---|---|
| A1 | **OpenRouter = preset OpenAiCompat** `https://openrouter.ai/api/v1` | `ProviderPresets.kt:90` | P49 |
| A2 | **Gemini debugging checklist** (header `x-goog-api-key`, RESOURCE_EXHAUSTED, finishReason terminator, blockReason, schema sanitizer) | `GeminiModel.kt`, `ModelHttp.geminiError` | **P48-① BUG utama** |
| A3 | **KeyPoolManager + KeyRotation + RateLimitGovernor** (port hampir verbatim, pure JVM ~300 LOC) | `model/KeyPoolManager.kt`, `KeyRotation.kt`, `net/RateLimitGovernor.kt` | P48-② multi-key 429 |
| A4 | **Skema pesan netral provider** `Part(...opaque)` + strip opaque/Thinking milik model lain | `model/Messages.kt`, `ModelCaller.viewFor` | P49 ganti provider tanpa hilang riwayat |
| A5 | **ProfileStore pemilik** (20 kalimat, substring-anchored, superseded) | `learn/memory/ProfileStore.kt` | P51 kalibrasi pemilik |
| A6 | **Envelope `<context kind source trust>`** untuk semua injeksi konteks | `agent/ContextBuilder.kt` | semua injeksi (memori/knowledge) |
| A7 | **RetryPolicy + Failover decision table** (transient set, backoff+jitter, budget 5 menit) | `agent/RetryPolicy.kt`, `Failover.kt` | P48 failover |
| A8 | **Redactor** (mask sk-/Bearer/password SEBELUM ke disk/log) | `run/record/Redactor.kt` | logging anztdroid |

### Tier B — skeleton arsitektur, effort sedang
| # | Adopsi | Referensi | Untuk anztdroid |
|---|---|---|---|
| B1 | Prompt-as-resource + PromptVersion hash | `prompts/README.md`, `prompt/Prompts.kt` | kebersihan prompt |
| B2 | Intent gate (DISCUSS/READ/ACT) sebelum aksi | `agent/IntentGate.kt` (80 baris) | anti aksi hallucinated |
| B3 | Steer mid-run (race model call vs steer channel) | `run/RunInbox.kt`, `AgentLoopFinish` | voice UX "ngomong sambil jalan" |
| B4 | Run event log JSONL + StopSummary + Outbox recovery | `run/record/`, `RunRecovery.kt` | debugging + "lanjutkan" |
| B5 | Ask/confirm sebagai CompletableDeferred dengan timeout deny-default | `agent/UserExchange.kt` | konfirmasi aman |
| B6 | UsageMeter anchor-based (estimasi token tanpa re-tokenize) | `agent/UsageMeter.kt` (35 baris) | kompresi konteks |
| B7 | Trigger definition + ledger claim-before-dispatch + 1 exact alarm | `trigger/Triggers.kt`, `TriggerRuntime.kt` | jadwal/reminder anztdroid |
| B7b | reminderText shortcut — reminder fix TANPA model | `TriggerRuntime.kt:261-271` | reminder murah |
| B8 | Notifikasi dengan action button + RemoteInput inline reply | `TaskNotifications.kt` | notif hasil task |
| B9 | Export markdown/json + redaksi 2 level | `core/export/`, `ExportRedactor.kt` | backup chat |
| B10 | Memory provenance gate + SensitiveFilter-lite + EncryptedMemoryFile (quarantine!) | `MemoryStore.kt`, `SensitiveFilter.kt`, `EncryptedMemoryFile.kt` | memori anztdroid |
| B11 | Self-check "N tes kompatibilitas" | `selfcheck/SelfCheck.kt` | wizard P50 |
| B12 | Skill validator 5-bagian + pending→trial→suspend | `SkillDrafter.kt`, `SkillOutcomes.kt` | skill anztdroid nanti |

### Tier C — kontrol perangkat untuk MERGING ke anztdroid (fokus: menulis pesan + kirim WhatsApp, bukan SMS langsung)

> Klarifikasi Pak: target device control = **menulis pesan & mengirim pesan WhatsApp** + buka app
> + simpan kontak + buka URL browser. Bukan kirim SMS langsung (Mika sendiri tidak pernah kirim
> SMS langsung — tidak ada satu pun SmsManager di seluruh repo; anztdroid juga pakai draft + layar
> konfirmasi, sejalan).

| # | Tingkat | Isi | Referensi |
|---|---|---|---|
| C1 | **Intent-only (SUDAH MERGED di anztdroid v14)** | **kirim WhatsApp**: `ACTION_SEND`/`smsto: wa.me` prefill teks + kontak/nomor → user tap kirim (atau lanjut C2 untuk tap otomatis); buka app; buka URL browser; simpan kontak (WRITE_CONTACTS); SET_ALARM/TIMER (permission normal); `<queries>` ter-target API 30+ | `SystemIntents.kt`, `OpenLink.kt`, `ShareIntent.kt`, manifest L81-121 — sudah jadi `kirim_whatsapp`, `buka_aplikasi`, `buka_url`, `simpan_kontak` di `AgentTools.kt` anztdroid |
| C2 | **AccessibilityService (kandidat merging berikut)** | baca tree layar depan, tap via ACTION_CLICK → dispatchGesture fallback, **verifikasi "app benar-benar terbuka"**, **auto-tap tombol kirim WhatsApp setelah prefill**, takeScreenshot API 30+; flag `secret` untuk field password | `a11y/ScreenAccessibility.kt`, `ScreenReader.kt`, `MainScreenCapture.kt` |
| C3 | **adb helper + virtual display — KEPUTUSAN PAK: TIDAK DIPERLUKAN, keluar dari rencana merging** (arsip referensi saja) | pairing SPAKE2 dari nol (1.2 kLOC), helper app_process, VirtualDisplay OWN_FOCUS API 34+ — kontrol app APA PUN di layar tersembunyi. anztdroid tidak butuh: scope device control tuntas via C1; kebutuhan auto-tap/verifikasi cukup lewat C2 (M8). Mahal + risiko adb + pairing menyulitkan pemilik | `device/adb/*`, `app/shell/*`, `ShellService.kt` |
| C-safety | Untuk SEMUA tingkat | payment/password selalu handover ke user; teks pesan WAJIB tampil di layar konfirmasi (kalimat user verbatim, bukan parafrase model); ScreenPort abstraksi agar backend bisa ditukar | `IrreversibleDetector.kt`, `Takeover.kt`, `core/screen/uistate/ScreenPort.kt`, `DeskTools.kt` (kutipan verbatim) |

### Tier D — anti-adopt (konsep bagus, salah budget untuk anztdroid sekarang)
proot sandbox penuh, CDP browser automation stack, relay gateway, sistem plugin,
persona-option system, EvidenceLedger/Grounding penuh (butuh screen automation dulu),
PersonalAgent companion, digest piramida 4 tingkat, multi-screen channels,
**stack adb wireless-debugging (C3 — keputusan Pak: anztdroid tidak perlukan wireless debugging;
kontrol cukup Intent C1, auto-tap cukup AccessibilityService C2/M8)**.

---

## 7. Prinsip Lintas-Bidang yang Layak Dicuri (1 kalimat masing-masing)

1. **Validasi output model terhadap fakta sumber-user DI KODE, bukan percaya prompt** — quote harus
   substring ucapan user; nominal harus cocok layar; draft skill lolos validator yang sama dengan
   tulisan tangan. (Pengali keamanan termurah.)
2. **Riwayat append-only, jangan pernah mutasi pesan terkirim** — runtime state ditambahkan ke
   pesan TERAKHIR, bukan ditulis ulang → prompt cache stabil.
3. **Prefix prompt byte-stable dalam satu task** — system prompt dirakit sekali; perubahan hanya
   dari titik ekspansi grup ke depan.
4. **Fakta = knowledge, aturan = approval layer, pengalaman = memory, keterampilan = skill** —
   empat penyimpanan berbeda, tidak dicampur.
5. **Data pihak ketiga selalu dibungkus Untrusted** — `<context>`, notifikasi, hasil web: data,
   bukan instruksi.
6. **Crash-safety via persist-before-dispatch** — claim slot dulu, baru kerjakan.
7. **Ganti provider = operasi tingkat wiring; adaptor stateless; riwayat netral** — tidak ada
   dialek provider yang bocor ke storage.
8. **Reminder fix tidak butuh model** — jangan nyalakan LLM untuk hal deterministik.
9. **Anti-nagging**: progres 90 detik diam; ending selalu dilaporkan.
10. **Teks yang dibacakan (voice) dibangun beda** — SPOKEN_STYLE: tanpa markdown/list/emoji/link.
