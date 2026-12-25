# Translation sheet

Builds the spreadsheet a translator fills in to add a new language to SenseScan.

It holds two sources in one sheet:

- the announced wording of the shared core (`SenseScanWording` in `:guidance-core`), with each
  key's context note;
- the native Android screen labels in `ui-android`, `feedback-android` and `app`
  (`src/main/res/values/strings.xml` and `values-es/strings.xml`), including plurals and
  string arrays; strings marked `translatable="false"` are skipped. Their context is the XML
  comment directly above the string (the Spanish file's first), or a generic one.
- the iPhone's own screen labels, those of the scan screens in
  `ios/SenseScanKit/Sources/SenseScanKit/Resources` and the app's in `ios/SenseScan/Resources` (`Localizable.strings`,
  `InfoPlist.strings` and the Siri phrases of `AppShortcuts.strings`, `en.lproj` and `es.lproj`). Their markers are written as Android's (`%@` as
  `%s`, `%lld` as `%d`), and a text equal to an Android one, also when only the numbering of its
  markers differs, joins that row. Their context starts with «iPhone:» and their hidden name with `ios/`.

Rows with identical English text, Spanish text and plural form appear once; the hidden
key columns list every destination of that text, one per line.

The workbook has a «Cómo se usa» sheet with instructions in Spanish, then «Frases» with the
columns Contexto, Forma, Inglés, Español, the target language, its observations column, and
the hidden Nombre nuevo and Nombre en Android. «Frases» is protected without a password so only
the language and observations columns are editable.

## Run

Needs Python 3 with `openpyxl` (`py -3 -m pip install openpyxl`).

```bash
./gradlew :guidance-core:exportWording
py -3 tools/translation-sheet/export_sheet.py \
  --catalog guidance-core/build/wording/catalog.json \
  --repo . \
  --language "Alemán" \
  --out <path>/SenseScan-traduccion-aleman.xlsx
```

`--language` is the target language's name in Spanish (default «Alemán»); it names the two
editable columns and appears in the instructions. Write the output outside the repository.

## Suggestions

`--suggestions suggestions/<tag>.json` adds a locked «<Idioma>: sugerencia» column before the
translator's own column, which stays empty on purpose. The file maps a row key, the row's first Android name plus
`|` and its form (for example `sensescan_speech_code_sighted|única`), to a draft. The script
reports rows without a suggestion and unknown keys.

`--dump-rows rows.json` writes every row's key, form, English, Spanish and context, which is the
input for drafting suggestions. `suggestions/de.json` holds an AI-drafted German draft of all
rows, for reference only.

## Country variant

`--variant Portugal` adds an editable «Portugal: diferencia» column after the language column,
for a language with one shared translation and a few rows one country says differently (the
Portuguese sheet: Brazilian base, Portugal differences).
`--variant-suggestions suggestions/pt-PT.json` adds a locked «Portugal: sugerencia» column with
the drafted differences; that file lists only the rows that differ.

The native labels come from every `values/*strings*.xml` file of each module (`strings.xml`,
`help_strings.xml`, `about_strings.xml`), each paired with the file of the same name in
`values-es`.

## Not built yet

Importing a filled sheet back into the catalog and the `strings.xml` files waits for the
first translated sheet and for the decision to ship that language.
