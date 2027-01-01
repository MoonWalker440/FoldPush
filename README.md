# 📁 FoldPush

A **GitHub client for Android**, built with Kotlin, Jetpack Compose and Material 3. Its headline feature is uploading many files, ZIPs or whole folders as **one commit** 🚀. It can also hand work to **AI agents** 🤖 (Claude, Codex, Cursor, OpenCode) running on your own CloudCLI server.

---

## 📸 Screenshot

<details>
 <summary>Expand</summary>

<br>

<p align="center">
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201017.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201021.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201036.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201048.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201053.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201057.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201102.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201106.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201111.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201124.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201138.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201143.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201148.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201155.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201214.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201226.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201313.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201320.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201329.jpg" width="30%" />
  <img src="https://raw.githubusercontent.com/MoonWalker440/FoldPush/b56c513187d6a768df1bad198637defbf96e58f4/Screenshot/Screenshot_20261231_201341.jpg" width="30%" />
</p>

</details>

## ✨ Features

### 📤 Upload
- 🗂️ **Multi-file, ZIP and folder** upload pushed as a **single commit**
- 🎯 **Choose where it goes:** branch dropdown, folder browser (with **New folder here**) and a target-folder field
- 📦 ZIPs are uploaded **as ZIP files** by default; turn on **Extract ZIPs** to unpack them
- 👀 **Preview** every file and **untick** what you don't want, **rename** staged items
- 📊 Live **progress and speed**; a failed push can be **retried** without re-sending finished files
- 🖼️ **Shrink big photos**, or **pack everything into one ZIP**
- 🌿 **Push to a new branch and open a pull request** in one step
- 💾 **Upload presets** (branch, folder, options) you can save and reuse
- 🚫 **Skip patterns** (`build/`, `*.log`, `node_modules/`) in Settings
- 📲 **Share files** from any app into FoldPush; set a **default repository** in Settings and shared files open its Upload tab
- 🔒 Upload and edit are **hidden on repositories you can't push to**
- 📏 Single files up to **30 MB**

### 📁 Code
- ✅ **Long-press to select** files or folders, then **Move / Rename** or **Delete** them in one commit
- ⬇️ **Download the repo as a ZIP**, 🍴 **fork**, and **sync a fork** with upstream (repo ⋮ menu)
- 🕵️ **Blame** view, ⭐ **bookmarks**, file history and restore
- 📝 Markdown files switch between **rendered and raw**
- ⋮ The file screen keeps **Preview, Edit and Save** on top; Bookmark, Blame, History, Ask AI, Copy and Delete live in the menu

### 🐙 GitHub
- 🔔 **Inbox** with CI status icons (✅ green tick, ❌ red cross, ➖ grey dash), workflow and branch, plus an option to **ignore old notifications**
- 🔀 **Issues and pull requests**: checks, update branch, ready for review, reviewers, delete branch after merge, reviews and merge methods
- 🐞 **New issue** with templates, labels, assignees and milestone; **emoji reactions** on comments; unsent text is kept as a **draft**
- 📦 **Releases**: create, attach files, download, install APK
- 🌿 **Branches and tags**, commit view, compare, file history and restore
- ⚙️ **Actions**: logs, re-run (failed jobs), variables, **run a workflow with its inputs**
- 📥 **Artifacts**: download with a **progress bar**, install APKs, and **delete** artifacts you no longer need
- 🔁 A **Re-run failed jobs** button on failed-build notifications
- 👥 **Followers and following** of any profile, plus stargazers, watchers and forks
- 📊 **Insights**, 🛡️ **security alerts**, 🔍 **code search**, in-repo file finder
- 🧑‍💻 **Profile README** card (choose which repo in Settings) and contribution graph
- 👉 **Swipe sideways** in a repo to move between Code, Issues, Pull requests, Commits and Actions
- 📋 **Long-press to select and copy** text in READMEs, issues and comments; **copy buttons** on code blocks and files

### 🤖 AI
Open it from **You → AI assistant**, or from a repo's menu → **Ask AI about this repo**.
- 🧠 **Choose the AI:** Claude, Codex, Cursor or OpenCode
- 🎯 **Choose the task:** Ask, Explain, Review, Edit code (new branch) or **Edit + PR** (opens a pull request)
- ⚡ Answers **stream live**, and follow-up messages continue the same session
- 🛠️ **Ask AI** on a failed job log ("why did this fail?") or on any file you are viewing
- 💬 **Chat history survives restarts**

### 🎨 Look and feel
- 🔤 **Nunito** font, larger text, text size up to **Extra large**
- 🖤 **True AMOLED black** (pure `#000000` app bars, screens and navigation bar)
- 📐 Compact list density, 📌 pinned repos, 🟢 language colour dots
- 🔐 **Biometric app lock** (also hides the app from screenshots and recents)

---

## 🛠️ Setting up the AI server

FoldPush talks to [CloudCLI / claudecodeui](https://github.com/siteboon/claudecodeui) through its **Agent API**.

1. 🖥️ Run **CloudCLI** on a computer or server that has the AI CLIs installed and signed in.
2. 🔑 Open its web page once, go to **Settings → API keys**, and create a key.
3. 📱 In FoldPush open **AI**, tap the ⚙️ gear, enter the **server address** and the **key**, and tap **Test**.

> ⚠️ The address must be **`https://...`**. The only plain `http://` allowed is `http://localhost` for a server on the same phone. To reach a home computer safely, use a tunnel that gives you https (**Tailscale Serve** or **Cloudflare Tunnel**).

### 🔐 Where the AI keys come from

FoldPush itself needs only the **CloudCLI API key** from step 2. Each AI signs in **on the server**, not in the app:

| AI | How to sign in on the server |
|---|---|
| 🟠 **Claude** | Run `claude` and log in with your Claude account, or use an API key from **https://console.anthropic.com** |
| 🟢 **Codex** | Run `codex login` (ChatGPT account), or use an API key from **https://platform.openai.com/api-keys** |
| 🔵 **Cursor** | Run `cursor-agent login` with your Cursor account |
| ⚪ **OpenCode** | Run `opencode auth login` and add the provider key you want to use |

Check each tool's own docs for the latest steps, since the CLIs change often. CloudCLI's web page also shows each provider's sign-in status.

The repository box takes `owner/name` (the server clones it) or a folder on the server starting with `/`. Turn on **Send my GitHub token** in the AI settings if the repo is private and the server has no GitHub token of its own.

---

## 🏗️ Building

Push this project to GitHub and run the workflow in `.github/workflows`. It builds one **minified release APK** (smooth, recommended) and uploads it as an artifact named `FoldPush-v<version>-release`. The version goes up with every run, so each build installs over the last one.

A debug APK is **not** built normally. It only appears if you start the workflow by hand and tick the **debug** box.

### 🔑 Signing (so new builds install over old ones)

Every build must be signed with the **same key**. The key is **not stored in the repository**. Add these four **Actions secrets** (Settings → Secrets and variables → Actions):

| Secret | Value |
|---|---|
| `PUSHHUB_KEYSTORE_BASE64` | the keystore file encoded as base64 (one line) |
| `PUSHHUB_KEYSTORE_PASSWORD` | the keystore password |
| `PUSHHUB_KEY_ALIAS` | the key alias |
| `PUSHHUB_KEY_PASSWORD` | the key password |

The build stops with a clear message if any secret is missing. Stray spaces and line breaks in the secrets are ignored. Never commit the keystore or its passwords.

### 🔑 Getting your GitHub token (classic)

FoldPush signs in with a **classic personal access token** (fine-grained tokens don't support notifications).

1. 🌐 Open **https://github.com/settings/tokens** (or GitHub → your profile picture → **Settings** → **Developer settings** → **Personal access tokens** → **Tokens (classic)**).
2. ➕ Tap **Generate new token** → **Generate new token (classic)**.
3. 📝 Give it a name (for example `FoldPush`) and choose an expiry.
4. ✅ Tick these scopes: **`repo`**, **`workflow`**, **`notifications`**, **`read:org`**, **`user`**, **`gist`**. Also tick **`delete_repo`** only if you want to delete repositories from the app.
5. 📋 Tap **Generate token** and **copy it right away**, because GitHub shows it only once.
6. 📲 Paste it into FoldPush on the sign-in screen.

> ⚠️ Treat the token like a password. FoldPush stores it **encrypted** on your phone and only sends it to GitHub.

---

---

## 🔤 Font

`app/src/main/res/font/nunito_bold.otf` is the supplied **Nunito Bold**. `nunito_regular.otf` is currently a **copy of it**; replace that file with a real Nunito Regular to get lighter body text.

---

## 🙏 Credits

- 🤖 **[siteboon/claudecodeui (CloudCLI)](https://github.com/siteboon/claudecodeui)** by **Siteboon**: FoldPush's AI feature works with CloudCLI's **Agent API**. I read its source to learn the API (`POST /api/agent`, API-key auth, streamed events, provider list). No code was copied; FoldPush just talks to a CloudCLI server you run. CloudCLI is licensed **AGPL-3.0**.
- 🔤 **Nunito** font by **Vernon Adams** and contributors (SIL Open Font License).

---

## ⚖️ Licence note

Written from scratch. Check the licences of the projects credited above before distributing.
