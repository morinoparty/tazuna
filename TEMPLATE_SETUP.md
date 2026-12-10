# テンプレートの初期化手順

[PluginTemplateKt](https://github.com/morinoparty/PluginTemplateKt) から作成したリポジトリを、新しいプラグイン用に書き換えるための手順書です。
AI エージェントに渡すことを想定していますが、手作業でも同じ手順で進められます。
**初期化が終わったら、このファイルは削除します** (手順 6)。

## エージェントへの指示

- 作業の前に、次の表の値をユーザーの依頼文から読み取ってください。必須の値が欠けている場合は、推測せずにユーザーに質問してください。
- リポジトリが `morinoparty/PluginTemplateKt` 自身の場合 (`git remote get-url origin` で確認) は、初期化せずに作業を中止してください。
- 手順は上から順に実行し、最後に「完了条件」をすべて確認してください。
- GitHub の設定や Secrets は変更せず、「ユーザーに依頼すること」を最後に伝えてください。

| 値 | 例 | 必須 | 条件 |
|----|----|------|------|
| プラグイン名 (`NAME`) | `MyPlugin` | はい | クラス名にも使うため、英字で始まる PascalCase の英数字 |
| ID (`ID`) | `myplugin` | いいえ (プラグイン名を小文字にしたもの) | 小文字の英字で始まる英数字。パッケージ名、コマンド名、Velocity の ID に使う |
| グループ (`GROUP`) | `com.example` | はい | Java のパッケージ名。morinoparty のプラグインなら `party.morino` |
| GitHub リポジトリ (`REPO`) | `example/MyPlugin` | はい | `所有者/リポジトリ名` |
| 説明 | `A home teleport plugin` | はい | 英語の 1 文 |
| 作者 | `Alice <alice@example.com>` | はい | ライセンスヘッダーと Velocity の `authors` に使う |
| Modrinth の URL | `https://modrinth.com/plugin/myplugin` | いいえ | ない場合はドキュメントサイトにリンクを表示しない |

## 1. 名前を一括で置き換える

リポジトリの直下で、値を書き換えてから bash で実行します。

```bash
export NAME=MyPlugin ID=myplugin GROUP=com.example REPO=example/MyPlugin

# ファイルの内容
git grep -lzE 'PluginName|pluginname|party\.morino|morinoparty/PluginTemplateKt' -- . \
  ':!README.md' ':!TEMPLATE_SETUP.md' ':!docs/content/docs/index.mdx' |
  xargs -0 perl -pi -e '
    s{\[PluginTemplateKt\]\(https://github\.com/morinoparty/PluginTemplateKt\)}{[$ENV{NAME}](https://github.com/$ENV{REPO})}g;
    s{morinoparty/PluginTemplateKt}{$ENV{REPO}}g;
    s{party/morino/pluginname}{($ENV{GROUP} =~ tr{.}{/}r) . "/$ENV{ID}"}ge;
    s/PluginName/$ENV{NAME}/g;
    s/pluginname/$ENV{ID}/g;
    s/party\.morino\b/$ENV{GROUP}/g;
  '
# トップページは、テンプレートへのリンクを残すため名前だけを置き換える
perl -pi -e 's/PluginName/$ENV{NAME}/g' docs/content/docs/index.mdx

# パッケージのディレクトリ
git ls-files | grep -oE '^.*/party/morino/pluginname' | sort -u | while read -r dir; do
  new="${dir%party/morino/pluginname}${GROUP//.//}/$ID"
  [ "$dir" = "$new" ] && continue
  mkdir -p "$(dirname "$new")"
  git mv "$dir" "$new"
done

# クラスのファイル名
git ls-files | grep 'PluginName' | while read -r file; do
  git mv "$file" "${file//PluginName/$NAME}"
done
```

## 2. 一括置換できない値を書き換える

- `docs/src/lib/shared.ts`
  - `gitConfig` の `user` と `repo` を `REPO` に合わせる
  - Modrinth の URL がある場合は、`modrinthUrl` に設定する。ない場合は `undefined` のままにする (リンクは表示されない)
- `docs/src/routes/__root.tsx`: `description` を説明にする
- `velocity/build.gradle.kts`: `velocityPluginJson` の `description` と `authors` を書き換える
- `config/spotless/license-header.kt`: 作者を書き換え、`./gradlew spotlessApply` でヘッダーを付け直す
- `.agent/rules/01_about-projects.md`: 「このアプリケーションの概要」に説明を反映する

## 3. テンプレートの説明を新しいプラグインの説明に書き換える

- `README.md`: プラグインの説明に書き直す。「セットアップ」の手順 1 と 2 は削除し、ビルド方法や開発サーバーの起動方法など、引き続き使う内容は残す
- `docs/content/docs/index.mdx`: プラグインの説明に書き直す
- `docs/content/docs/introduction/getting-started.mdx`: 「プロジェクト名の変更」を削除し、ページの説明と冒頭の文を合わせる

## 4. サンプルコードを確認する

`ExampleCommand` (Paper / Velocity) は動作確認用のサンプルです。in-game テスト (`game-test/scenarios/hello.json`) がこのコマンドを使うため、最初のコマンドを実装するまでは残しておきます。
先に削除する場合は、登録している箇所と in-game テストのシナリオも合わせて変更してください。

## 5. 生成と検証

```bash
bash .agent/build.sh       # CLAUDE.md / AGENTS.md を生成する
./gradlew ktlintFormat     # パッケージ名が変わると import の順序も変わるため、整形し直す
./gradlew clean build
(cd docs && pnpm install && pnpm check && pnpm typecheck && pnpm build)
```

`ktlintFormat` と `clean build` は、1 つのコマンドにまとめると Gradle が途中で止まるため、分けて実行してください。

## 6. このファイルを削除する

```bash
git rm TEMPLATE_SETUP.md
```

## 完了条件

- 手順 5 のコマンドがすべて成功している
- 次のコマンドの結果が、`docs/content/docs/index.mdx` にあるテンプレートへのリンクだけになっている

  ```bash
  git grep -nE 'PluginName|pluginname|PluginTemplateKt|TEMPLATE_SETUP'
  ```

- グループを `party.morino` から変えた場合は、次のコマンドの結果が空になっている

  ```bash
  git grep -nE 'party[./]morino'
  ```

## ユーザーに依頼すること

リポジトリの管理者が GitHub で設定する項目です。

- [ ] GitHub Pages を有効にする (Source は GitHub Actions)。公開パスは `deploy_docs.yml` が Pages の設定から取得するため、カスタムドメインの有無で設定を変える必要はない
- [ ] プレビュー (`preview.yml`) を使う場合は、S3 の Secrets をリポジトリから参照できるようにする: `MORINOPARTY_CI_AWS_ACCESS_KEY_ID`、`MORINOPARTY_CI_AWS_SECRET_ACCESS_KEY`、`MORINOPARTY_CI_AWS_REGION`、`MORINOPARTY_CI_S3_ENDPOINT`、`MORINOPARTY_CI_S3_UPLOAD_BUCKET`、`MORINOPARTY_CI_S3_PUBLIC_URL` (PR コメントに載せる公開 URL のベース)
- [ ] CI で configuration cache を使う場合は、Secrets に `GRADLE_ENCRYPTION_KEY` を設定する (任意)
- [ ] Orca を使う場合は、リポジトリ設定の Setup Script を設定する (`docs/content/docs/development/orca-setup.mdx` を参照)
