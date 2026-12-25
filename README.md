# Tazuna

morinoparty の Minecraft ネットワーク向けの Paper プラグインです。
1 回使い切りのアイテム「すごい手綱」で、動物を別のサーバーへ一方通行で移動させます (例: res → main)。

- 同じ Velocity プロキシに接続された Paper サーバー間での移動を対象とします。導入するのは Paper プラグインだけで、プロキシ側に専用のプラグインは必要ありません。
- 「すごい手綱」のアイテム自体には動物のデータを保存しません。移動中の動物は、両方のサーバーから接続できる PostgreSQL に預けます。
- 移動の対象にできるエンティティの種類は、HOCON 形式の `config.conf` で設定します。
- 以前のデータパック (`moripa_ball`) と MobBall のボールを投げて、中身のモブを出せます。詳しくは `docs/content/docs/introduction/moripa-ball.mdx` を参照してください。

## 使い方

1. PostgreSQL のデータベースを用意します。テーブルはプラグインが自動で作成します。
2. プラグインの JAR を、移動元と移動先の両方の Paper サーバーの `plugins/` に入れて起動します。
3. 両方の `plugins/Tazuna/config.conf` に同じデータベースを設定し、移動元だけに `destination` (移動先のサーバー名) を設定して再起動します。
4. `/tazuna give <player> [amount]` (権限: `tazuna.command.give`) で「すごい手綱」を渡します。
5. プレイヤーが「すごい手綱」で動物をつなぎ、つないだままサーバーを移動すると、動物が移動先に現れます。

設定と翻訳の変更は、`/tazuna reload` (権限: `tazuna.command.reload`) で反映できます。`database` の変更だけは再起動が必要です。

設定項目や詳しい挙動、既知の制限は、ドキュメントの「導入と設定」(`docs/content/docs/introduction/installation.mdx`) と「すごい手綱」(`docs/content/docs/introduction/sugoi-tazuna.mdx`) を参照してください。

## モジュール構成

| モジュール | 説明 |
|-----------|------|
| `common` | モジュール間で共有するコード |
| `paper` | Paper (Bukkit) プラグイン |
| `api` | 外部プラグイン向け公開 API |

## 技術スタック

バージョンは執筆時点のものです。最新の値は `gradle/libs.versions.toml` と `docs/package.json` を参照してください (Dependabot が更新します)。

### プラグイン

- **Kotlin** 2.5 / **Java** 25 - 言語・ツールチェーン
- **Paper API** 26.3 - Minecraft サーバー API (`paper-plugin.yml` の `apiVersion` と開発サーバーも 26.3)
- **Cloud** - コマンドフレームワーク (Incendo)
- **Koin** - 依存性注入
- **MCCoroutine** - Kotlin Coroutines の Minecraft 統合
- **kotlinx.serialization** - シリアライズ・設定ファイル (HOCON) の読み込み
- **adventure-nbt** - 以前のもりぱボールの中身の読み込み
- **Exposed** / **PostgreSQL JDBC Driver** - 移動中の動物を預けるデータベースへの接続
- **Shadow** / **run-paper** / **resource-factory** - JAR 生成・開発サーバー・`paper-plugin.yml` の生成

### テスト・品質管理

- **JUnit** / **MockK** / **MockBukkit** / **koin-test** - ユニットテスト
- **[fukurou](https://github.com/morinoparty/fukurou)** - 実際のプロキシ・Paper サーバー 2 台・クライアント・PostgreSQL で動かす in-game テスト (`paper/src/gameTest/`)
- **ktlint** / **detekt** / **Spotless** (ライセンスヘッダー) / **Dokka** (API ドキュメント)

### ドキュメントサイト (`docs/`)

- **[Fumadocs](https://fumadocs.dev/)** - ドキュメントフレームワーク
- **[TanStack Start](https://tanstack.com/start)** - React フレームワーク (静的サイトとしてプリレンダー)
- **[Vite+](https://viteplus.dev/)** (`vp`) - 開発サーバー・ビルド・フォーマット・リント
- **[Chlorophyll](https://www.npmjs.com/package/@morinoparty/chlorophyll-react)** (`@morinoparty/chlorophyll-react`) - morinoparty のデザインシステム。デザイントークンを Panda CSS のプリセットから生成します

## 必要環境

- **Java** 25 (Temurin 推奨)
- **Gradle** 9.x (Wrapper 同梱)
- **Node.js** 26 / **pnpm** 10.26.1 (ドキュメントビルド用。pnpm の版は `docs/package.json` の `packageManager` で固定)
- **[Task](https://taskfile.dev/)** (タスクランナー、任意)

## セットアップ

### 1. AI エージェント向け指示ファイルの生成

`CLAUDE.md` / `AGENTS.md` は `.agent/rules/` から生成されるファイルで、git には含めていません (`.gitignore` 済み)。
クローン直後や新しい worktree を作成した直後、`.agent/rules/` を編集したあとに生成してください。
人格や汎用的なルールは各自のマシンのグローバル設定で管理し、`.agent/rules/` にはこのリポジトリ固有のルールだけを置きます。

```bash
bash .agent/build.sh

# または Task を使用
task agent
```

[Orca](https://github.com/stablyai/orca) で worktree を作成する場合は、リポジトリ設定の Setup Script でこの生成を自動化できます。
詳しくはドキュメントの「Orca のセットアップ」(`docs/content/docs/development/orca-setup.mdx`) を参照してください。

### 2. ビルド

```bash
# Gradle ビルド (ユニットテストも実行される)
./gradlew build

# テストを省略する場合
./gradlew build -x test

# または Task を使用 (clean build)
task build
```

プラグインの JAR は `paper/build/libs/*-all.jar` に出力されます。

### 3. 開発サーバー起動

```bash
# Paper テストサーバー
./gradlew :paper:runServer

# または Task を使用
task run
```

### 4. ドキュメント開発

`docs/` は単独の pnpm プロジェクトです (Fumadocs + TanStack Start + Vite+)。

```bash
cd docs
pnpm install
pnpm dev          # 開発サーバー (http://localhost:3000/)

pnpm check        # フォーマット・リント (vp check --fix)
pnpm check:ci     # フォーマット・リントの検証のみ (vp check)
pnpm typecheck    # 型チェック (tsc --noEmit)
pnpm build        # 静的サイトを docs/out に出力 (vp build)

# または Task を使用
task docs         # pnpm install + pnpm dev
task docs:build   # pnpm install + pnpm build
```

ドキュメントはサイトのルート (`BASE_PATH` 直下) に配置され、トップページがそのままドキュメントの最初のページになります。
サブパスに配置する場合は `BASE_PATH` を指定してビルドします (例: `BASE_PATH=/Tazuna/abc1234/docs pnpm build`)。
Dokka の API ドキュメントは `./gradlew dokkaGenerate` で `docs/public/dokka` に出力され、ビルド時に `docs/out/dokka` にコピーされます。

## Task コマンド一覧

| コマンド | 説明 |
|---------|------|
| `task build` | 全モジュールをビルド (`./gradlew clean build`、テストを含む) |
| `task run` | Paper 開発サーバーを起動 |
| `task docs` | ドキュメント開発サーバーを起動 (`pnpm install` + `pnpm dev`) |
| `task docs:build` | ドキュメントを静的サイトとしてビルド (`docs/out`) |
| `task check` | フォーマット (`ktlintFormat`) + ビルド |
| `task clear` | session.lock ファイルを削除 |
| `task license` | ライセンスヘッダーを付与・更新 (`spotlessApply`) |
| `task license:check` | ライセンスヘッダーを検証 (`spotlessCheck`) |
| `task agent` | `.agent/rules/` から `CLAUDE.md` / `AGENTS.md` を生成 |

## ビルド時定数 (BuildConstants)

`common/build.gradle.kts` の `generateBuildConstants` タスクが、ビルドのたびに `BuildConstants.kt` を生成します。

| 定数 | 値の由来 | 主な用途 |
|------|---------|---------|
| `BuildConstants.VERSION` | `gradle.properties` の `version` | ログ出力やバージョン表示など |

`const val` なので、アノテーション引数のようにコンパイル時定数が必要な場所でもそのまま使えます。

## 実行時ライブラリ

プラグインの JAR には Kotlin 標準ライブラリや Koin などの依存を同梱せず、`TazunaLoader` がサーバー起動時に Maven Central のミラーから取得します (JAR は約 9MB → 約 125KB)。
取得するライブラリの一覧 (`paper-libraries.txt`) はビルド時に `runtimeClasspath` から自動生成されます。
`party.morino` のモジュールと `-SNAPSHOT` 版のみ JAR に同梱します (cloud もリリース版を実行時に取得します)。条件は `paper/build.gradle.kts` の `isBundled` で変更できます。

## GitHub Actions

| ワークフロー | トリガー | 説明 |
|-------------|---------|------|
| `check_pull_request.yml` | Pull Request / Push to main | ビルドチェック・実行時ライブラリがミラーに存在するかの確認・docs の lint / 整形 / 型チェック (`pnpm check:ci` / `pnpm typecheck`) |
| `preview.yml` | Pull Request | プレビュービルド・fukurou の in-game テスト・S3 アップロード・PR コメント (アップロードする内容は docs の Preview Uploads を参照) |
| `upload.yml` | Release published | GitHub Release に JAR をアップロード |
| `release.yml` | Push to main | Release Drafter でドラフトリリース作成 |
| `deploy_docs.yml` | Push to main (docs/) | GitHub Pages にドキュメントデプロイ |
| `dependabot_auto_merge.yml` | Dependabot PR | 自動マージ |
| `sync-label.yml` | labels.json 変更 | GitHub ラベル同期 |

## ライセンス

CC0-1.0

### ライセンスヘッダー

Kotlin / Java ソースと `*.gradle.kts` には [Spotless](https://github.com/diffplug/spotless) でライセンスヘッダーを付与します。
ヘッダー本文は `config/spotless/license-header.kt` に一元管理されており、`$YEAR` が年に置き換わります (既存ファイルは `開始年-現在年` に更新されます)。

```bash
# ヘッダーを付与・更新
task license        # = ./gradlew spotlessApply

# ヘッダーの検証のみ
task license:check  # = ./gradlew spotlessCheck
```

`build` / `check` は失敗しない設定 (`isEnforceCheck = false`) なので、任意のタイミングで実行してください。
