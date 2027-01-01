# Changelog

## Since v2.0.44

### New
- 📥 **Artifact downloads show progress**: a progress bar and percentage while an artifact or release asset downloads.
- 🗑️ **Delete artifacts** from a run's artifact list (asks first).

### Improved
- 🧭 **File screen top bar no longer crowds.** Preview, Edit and Save stay on top; Bookmark, Blame, History, Ask AI, Copy file and Delete moved into a ⋮ menu.
- 🔐 **Signing key moved out of the repository.** Builds are signed from GitHub Actions secrets with the same key as before, so the APK still installs over the old app.
- 🧪 The signing step now trims stray spaces from the secrets, finds the key alias on its own when the alias secret is slightly off, and prints the key fingerprint to the log.
- 🛑 The workflow stops early with a clear message when a signing secret is missing, instead of producing an APK that can't update your app.
- 📦 Only the normal **release** APK is built. The debug APK is opt-in from a manual run.
- 🗂️ The project source now lives directly in the repository instead of inside a ZIP.
