## このアプリケーションの概要
「Tazuna」という、Minecraftのプラグインです。1 回使い切りのアイテム「すごい手綱」で、動物をサーバー間で一方通行に移動させます (例: res → main)。Paper 向けのマルチモジュール構成です。

- プロキシ配下の Paper サーバーで動作します。配布するのは Paper プラグインだけで、プロキシ側の専用プラグインは作りません。
- 「すごい手綱」のアイテム自体には動物のデータを保存しません (ステートレス)。
- 移動の対象にできるエンティティの種類は、HOCON 形式の `config.conf` で設定します。
- 以前のデータパック (`moripa_ball`) と MobBall のボールは、投げると中身のモブを出せます (`compat` パッケージ)。移行期間のための機能で、`restore-moripa-ball` で無効にできます。
- 移動中の動物は PostgreSQL に預けます。ほかの外部ストア (Redis など) は使用しません。

## 主な技術スタック

### プラグイン
- Kotlin (言語) / Java 25 (ツールチェーン)
- PaperMC (MinecraftプラグインAPI)
- Koin (依存性注入)
- Cloud (コマンドフレームワーク)
- MCCoroutine (非同期処理)
- kotlinx.serialization (シリアライズ, HOCON 形式の設定ファイルの読み込み)
- adventure-nbt (以前のボールの中身の読み込み)
- Exposed / PostgreSQL (移動中の動物を預けるデータベース)
- Gradle (Kotlin DSL, バージョンは `gradle/libs.versions.toml` で管理) / Shadow (JAR 生成) / run-paper (開発サーバー)

### テスト
- JUnit Jupiter / MockK / MockBukkit / koin-test (ユニットテスト, `paper/src/test/`)
- [fukurou](https://github.com/morinoparty/fukurou) (実際のプロキシ・Paper サーバー 2 台・クライアント・PostgreSQL で動かす in-game テスト, `paper/src/gameTest/`。`.github/workflows/preview.yml` で PR ごとに実行される)

### 品質管理
- ktlint (フォーマット, `task check` で `ktlintFormat` を実行)
- detekt (静的解析, `detekt-baseline.xml` をベースラインとし、ビルドは失敗させない)
- Spotless (ライセンスヘッダーの付与・検証, ヘッダーは `config/spotless/license-header.kt`。`task license` / `task license:check`)
- Dokka (API ドキュメント生成)

### ドキュメント (`docs/`)
- Fumadocs (ドキュメントフレームワーク)
- TanStack Start (React フレームワーク)
- Vite+ (`vp` によるビルド・フォーマット・リント)
- Chlorophyll (`@morinoparty/chlorophyll-react`, morinoparty のデザインシステム。トークンは Panda CSS のプリセットから利用する)

## モジュール構成
- `common` - モジュール間で共有するコード
- `paper` - Paper (Bukkit) プラグイン
- `api` - 外部プラグイン向け公開API
