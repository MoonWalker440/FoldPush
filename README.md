# 📁 FoldPush

A **GitHub client for Android**, built with Kotlin, Jetpack Compose and Material 3. Its headline feature is uploading many files, ZIPs or whole folders as **one commit** 🚀. It can also hand work to **AI agents** 🤖 (Claude, Codex, Cursor, OpenCode) running on your own CloudCLI server.

> 🔑 **Package id:** `com.krish.pushhub` (unchanged, so new builds install over old ones). Always sign with `app/pushhub-release.jks`.

---

## ✨ Features

### 📤 Upload
- 🗂️ **Multi-file, ZIP and folder** upload pushed as a **single commit**
- 🚫 **Skip patterns** (`build/`, `*.log`, `node_modules/`) in Settings
- 📲 **Share files** from any app straight into FoldPush
- 🔒 Upload and edit are **hidden on repositories you can't push to**

### 🐙 GitHub
- 🔔 **Inbox** with CI status icons (✅ green tick, ❌ red cross, ➖ grey dash), workflow and branch, plus an option to **ignore old notifications**
- 🔀 **Issues and pull requests**: checks, update branch, ready for review, reviewers, delete branch after merge, reviews and merge methods
- 📦 **Releases**: create, attach files, download, install APK
- 🌿 **Branches and tags**, commit view, compare, file history and restore
- ⚙️ **Actions**: logs, re-run (failed jobs), variables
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

The repository box takes `owner/name` (the server clones it) or a folder on the server starting with `/`. Turn on **Send my GitHub token** in the AI settings if the repo is private and the server has no GitHub token of its own.

---

## 🏗️ Building

Push this project to GitHub and run the workflow in `.github/workflows`. It builds:
- ✅ a **minified release APK** (smooth, recommended)
- 🧰 a **debug APK** with the same signing key, as a fallback

🔑 Create a **classic** personal access token with these scopes: `repo`, `workflow`, `notifications`, `read:org`, `user`, `gist` (add `delete_repo` to delete repositories).

---

## 🔤 Font

`app/src/main/res/font/nunito_bold.otf` is the supplied **Nunito Bold**. `nunito_regular.otf` is currently a **copy of it**; replace that file with a real Nunito Regular to get lighter body text.

---

## ⚖️ Licence note

Written from scratch. **Tentako** and **OpenHub** (GPL-3.0) were used only as references for features and layout. Check licensing before distributing.
