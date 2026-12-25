"""Builds the translation spreadsheet from the core catalog and the Android and iPhone screen labels.

Run `./gradlew :guidance-core:exportWording` first; see README.md next to this file.
"""
import argparse
import json
import re
import xml.etree.ElementTree as ET
from pathlib import Path

from openpyxl import Workbook
from openpyxl.styles import Alignment, Font, Protection
from openpyxl.utils import get_column_letter

NATIVE_MODULES = ["ui-android", "feedback-android", "app"]
# The scan screens' module and the app. A file only one of them has is empty for the other.
IOS_RESOURCES = [Path("ios") / "SenseScanKit" / "Sources" / "SenseScanKit" / "Resources",
                 Path("ios") / "SenseScan" / "Resources"]
IOS_FILES = ["Localizable.strings", "InfoPlist.strings", "AppShortcuts.strings"]
FORMS = {"one": "uno", "other": "varios"}
WIDTHS = [55, 9, 45, 45, 30, 35, 30, 40]
SUGGESTION_WIDTH = 45


def row_key(row):
    """Stable id of a sheet row: its first Android name plus the plural form; suggestion files use it."""
    return f"{row['android'][0]}|{row['form']}"


def android_text(raw):
    """Decodes an Android string resource value the way aapt does for the cases we use."""
    raw = raw.strip()
    if len(raw) >= 2 and raw[0] == raw[-1] == '"':
        raw = raw[1:-1]
    else:
        raw = re.sub(r"\s+", " ", raw)
    escapes = {"n": "\n", "t": "\t", "'": "'", '"': '"', "@": "@", "?": "?", "\\": "\\"}
    return re.sub(r"\\(u[0-9a-fA-F]{4}|.)",
                  lambda m: chr(int(m.group(1)[1:], 16)) if len(m.group(1)) == 5 else escapes.get(m.group(1), m.group(1)),
                  raw)


def read_resources(path):
    """Maps (name, form) to (text, comment directly above or None); plurals give one/other forms."""
    if not path.exists():
        return {}
    root = ET.parse(path, ET.XMLParser(target=ET.TreeBuilder(insert_comments=True))).getroot()
    found, comment = {}, None
    for node in root:
        if node.tag is ET.Comment:
            comment = " ".join(node.text.split())
            continue
        if node.get("translatable") == "false":
            comment = None
            continue
        name = node.get("name")
        if node.tag == "string":
            found[(name, "única")] = (android_text("".join(node.itertext())), comment)
        elif node.tag == "plurals":
            for item in node:
                if item.tag == "item" and item.get("quantity") in FORMS:
                    found[(name, FORMS[item.get("quantity")])] = (android_text("".join(item.itertext())), comment)
        elif node.tag == "string-array":
            for index, item in enumerate(i for i in node if i.tag == "item"):
                found[(f"{name}[{index}]", "única")] = (android_text("".join(item.itertext())), comment)
        comment = None
    return found


def ios_text(raw):
    """Decodes a .strings value and writes its markers as Android's (%@ as %s, %lld as %d), so the
    translator sees one convention."""
    escapes = {"n": "\n", "t": "\t"}
    text = re.sub(r"\\(.)", lambda m: escapes.get(m.group(1), m.group(1)), raw)
    return re.sub(r"%(\d+\$)?(@|lld|ld|d)",
                  lambda m: f"%{m.group(1) or ''}{'s' if m.group(2) == '@' else 'd'}", text)


def numbered(text):
    """Numbers unnumbered markers in order (%s %d as %1$s %2$d), as Android writes them."""
    count = iter(range(1, 100))
    return re.sub(r"%(?!\d+\$)([sd])", lambda m: f"%{next(count)}${m.group(1)}", text)


def read_strings(path):
    """Maps a .strings key to (text, comment directly above or None)."""
    if not path.exists():
        return {}
    found, comment = {}, None
    pattern = re.compile(r'/\*(.*?)\*/|"((?:[^"\\]|\\.)*)"\s*=\s*"((?:[^"\\]|\\.)*)"\s*;', re.S)
    for match in pattern.finditer(path.read_text(encoding="utf-8")):
        if match.group(1) is not None:
            comment = " ".join(match.group(1).split())
            continue
        found[match.group(2)] = (ios_text(match.group(3)), comment)
        comment = None
    return found


def collect_rows(catalog, repo):
    rows, by_text = [], {}

    def add(context, form, en, es, new_name, android_name):
        key = (en, es, form)
        row = by_text.get(key)
        if row is None:
            row = by_text[key] = {"context": [], "form": form, "en": en, "es": es, "new": [], "android": []}
            rows.append(row)
        for column, value in (("context", context), ("new", new_name), ("android", android_name)):
            if value and value not in row[column]:
                row[column].append(value)

    for entry in catalog:
        form = FORMS[entry["form"]] if entry["kind"] == "plural" else "única"
        add(entry["note"], form, entry["en"], entry["es"], entry["id"], entry["legacy"])
    core_count, native_read = len(rows), 0
    for module in NATIVE_MODULES:
        res = repo / module / "src" / "main" / "res"
        # strings.xml first, then the other string files (help_strings.xml, about_strings.xml...) by name.
        files = sorted((res / "values").glob("*strings*.xml"), key=lambda p: (p.name != "strings.xml", p.name))
        for file in files:
            english, spanish = read_resources(file), read_resources(res / "values-es" / file.name)
            native_read += len(english)
            for (name, form), (en, en_comment) in english.items():
                es, es_comment = spanish.get((name, form), ("", None))
                context = es_comment or en_comment or f"Texto de pantalla en Android ({module})."
                add(context, form, en, es, None, f"{module}/{name}")
    # The iPhone's own labels. A text equal to an Android one joins its row, also when the iPhone
    # numbers nothing (%s) where Android numbers (%1$s); the rest are new rows.
    for resources, file in [(folder, name) for folder in IOS_RESOURCES for name in IOS_FILES]:
        english = read_strings(repo / resources / "en.lproj" / file)
        spanish = read_strings(repo / resources / "es.lproj" / file)
        native_read += len(english)
        for name, (en, en_comment) in english.items():
            es, es_comment = spanish.get(name, ("", None))
            if (en, es, "única") not in by_text and (numbered(en), numbered(es), "única") in by_text:
                en, es = numbered(en), numbered(es)
            context = es_comment or en_comment or "Texto de pantalla en iPhone."
            if file == "AppShortcuts.strings":
                context = "Frase que se le dice a Siri para abrir el escaneo. Deja ${applicationName} tal cual: es el nombre de la app."
            add(f"iPhone: {context}", "única", en, es, None, f"ios/{name}")
    return rows, core_count, native_read


def instructions(language):
    return [
        f"Esta planilla tiene los textos que SenseScan dice y muestra, en inglés y en español, para traducirlos al {language.lower()}.",
        "La hoja «Frases» tiene una fila por texto. Sus columnas son:",
        "Contexto: para qué sirve el texto y qué significa cada marcador. Léelo antes de traducir. "
        "Si empieza con «iPhone:», el texto es de la app para iPhone.",
        "Forma: «única» para un texto común. Cuando un texto cambia según una cantidad, ocupa dos filas: "
        "«uno» para una sola cosa y «varios» para cero o dos o más.",
        "Inglés y Español: el texto original. Están bloqueadas para que no se cambien por accidente.",
        f"{language}: escribe aquí la traducción.",
        f"{language}: observaciones: dudas o sugerencias sobre esa fila. No se copian a la aplicación; "
        "el equipo de SenseScan las revisa una por una.",
        "Los marcadores como %1$s o %2$s se reemplazan por un texto, por ejemplo un nombre o una fecha, y %1$d por un número. "
        "Cópialos tal cual en la traducción; puedes moverlos de lugar dentro de la frase. %% es un signo de porcentaje.",
        "Las dos últimas columnas están ocultas: tienen los nombres internos con los que la herramienta carga la traducción "
        "en Android y en iPhone. "
        "No las muestres ni las cambies.",
        f"La hoja «Frases» está protegida sin contraseña: solo se pueden editar las columnas {language} y {language}: observaciones.",
        "Si un mismo texto se usa en varios lugares, aparece una sola vez y tu traducción sirve para todos.",
    ]


def suggestion_lines(language):
    return [
        f"{language}: sugerencia: un borrador hecho por inteligencia artificial, solo como referencia. Está bloqueada. "
        f"La columna {language} sigue vacía a propósito: la traducción es tuya.",
        "Si una sugerencia te sirve tal cual, cópiala; si no, ignórala.",
        "Muchas personas no leen estos textos: los escuchan con un lector de pantalla. Lee cada frase en voz alta, "
        "como la diría una voz, y prefiere frases cortas, sin abreviaturas ni símbolos que una voz pueda leer mal.",
        "Más adelante, con la traducción cargada en la aplicación, alguien la escuchará en un teléfono con TalkBack "
        f"en {language.lower()} para encontrar las frases que suenen raras.",
    ]


def variant_lines(language, variant, with_suggestions):
    lines = [
        f"{variant}: diferencia: la columna {language} vale para todos los países. Escribe aquí la frase solo cuando "
        f"en {variant} se diría distinto, por ejemplo por una palabra que allí no se usa. Si la traducción sirve "
        "también allí, deja esta columna vacía.",
    ]
    if with_suggestions:
        lines.append(f"{variant}: sugerencia: el borrador de esa diferencia, también hecho por inteligencia artificial "
                     "y bloqueado. Está vacía en las filas donde el borrador general ya sirve.")
    return lines


def write_sheet(rows, language, out, suggestions=None, variant=None, variant_suggestions=None):
    """Writes the workbook. [variant] (a country, such as «Portugal») adds an editable
    «<variant>: diferencia» column for the few rows that country says differently, and
    [variant_suggestions] a locked draft of those differences next to the general draft."""
    font, bold = Font(name="Arial", size=11), Font(name="Arial", size=11, bold=True)
    wrap = Alignment(wrap_text=True, vertical="top")
    workbook = Workbook()
    howto = workbook.active
    howto.title = "Cómo se usa"
    howto.column_dimensions["A"].width = 110
    lines = instructions(language)
    if variant:
        lines[-2] = (f"La hoja «Frases» está protegida sin contraseña: solo se pueden editar las columnas {language}, "
                     f"{variant}: diferencia y {language}: observaciones.")
    lines += suggestion_lines(language) if suggestions is not None else []
    lines += variant_lines(language, variant, variant_suggestions is not None) if variant else []
    for line in lines:
        howto.append([line])
        cell = howto.cell(row=howto.max_row, column=1)
        cell.font, cell.alignment = font, wrap

    sheet = workbook.create_sheet("Frases")
    hints = ([f"{language}: sugerencia"] if suggestions is not None else []) + \
        ([f"{variant}: sugerencia"] if variant and variant_suggestions is not None else [])
    own = [language] + ([f"{variant}: diferencia"] if variant else []) + [f"{language}: observaciones"]
    sheet.append(["Contexto", "Forma", "Inglés", "Español", *hints, *own, "Nombre nuevo", "Nombre en Android"])
    for row in rows:
        drafts = ([suggestions.get(row_key(row))] if suggestions is not None else []) + \
            ([variant_suggestions.get(row_key(row))] if variant and variant_suggestions is not None else [])
        sheet.append(["\n\n".join(row["context"]), row["form"], row["en"], row["es"], *drafts, *([None] * len(own)),
                      "\n".join(row["new"]), "\n".join(row["android"])])
    first_own = 5 + len(hints)
    editable = range(first_own, first_own + len(own))
    for line in sheet.iter_rows():
        for cell in line:
            cell.font, cell.alignment = (bold if cell.row == 1 else font), wrap
            if cell.row > 1 and cell.column in editable:
                cell.protection = Protection(locked=False)
    widths = WIDTHS[:4] + [SUGGESTION_WIDTH] * len(hints) + [WIDTHS[4]] + [WIDTHS[4]] * (len(own) - 2) + WIDTHS[5:]
    letters = [get_column_letter(i + 1) for i in range(len(widths))]
    for letter, width in zip(letters, widths):
        sheet.column_dimensions[letter].width = width
    sheet.column_dimensions[letters[-2]].hidden = True
    sheet.column_dimensions[letters[-1]].hidden = True
    sheet.freeze_panes = "A2"
    sheet.protection.sheet = True
    workbook.save(out)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--catalog", required=True, type=Path, help="guidance-core/build/wording/catalog.json")
    parser.add_argument("--repo", default=Path("."), type=Path, help="repository root")
    parser.add_argument("--language", default="Alemán", help="target language name, in Spanish")
    parser.add_argument("--out", required=True, type=Path, help="output .xlsx")
    parser.add_argument("--suggestions", type=Path,
                        help="optional JSON {row key: draft}; adds a locked suggestion column")
    parser.add_argument("--dump-rows", type=Path,
                        help="optional: also write the rows as JSON (key, form, en, es, context) for drafting")
    parser.add_argument("--variant",
                        help="optional country, in Spanish (for example «Portugal»): adds an editable "
                             "«<variant>: diferencia» column for the rows that country says differently")
    parser.add_argument("--variant-suggestions", type=Path,
                        help="optional JSON {row key: draft} with only the rows where the variant differs; "
                             "needs --variant")
    args = parser.parse_args()
    if args.variant_suggestions and not args.variant:
        parser.error("--variant-suggestions needs --variant")

    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    rows, core_count, native_read = collect_rows(catalog, args.repo)
    if args.dump_rows:
        args.dump_rows.write_text(json.dumps(
            [{"key": row_key(r), "form": r["form"], "en": r["en"], "es": r["es"], "context": "\n\n".join(r["context"])}
             for r in rows], ensure_ascii=False, indent=1), encoding="utf-8")
    suggestions = json.loads(args.suggestions.read_text(encoding="utf-8")) if args.suggestions else None
    if suggestions is not None:
        unknown = set(suggestions) - {row_key(r) for r in rows}
        missing = [row_key(r) for r in rows if not suggestions.get(row_key(r))]
        print(f"Suggestions: {len(suggestions)} ({len(missing)} rows without one, {len(unknown)} unknown keys)")
    variant_suggestions = None
    if args.variant_suggestions:
        variant_suggestions = json.loads(args.variant_suggestions.read_text(encoding="utf-8"))
        unknown = set(variant_suggestions) - {row_key(r) for r in rows}
        print(f"{args.variant} suggestions: {len(variant_suggestions)} ({len(unknown)} unknown keys)")
    write_sheet(rows, args.language, args.out, suggestions, args.variant, variant_suggestions)
    print(f"Catalog entries: {len(catalog)} "
          f"({sum(e['kind'] == 'phrase' for e in catalog)} phrases, {sum(e['kind'] == 'plural' for e in catalog)} plural rows)")
    print(f"Native screen labels read: {native_read}")
    print(f"Sheet rows: {len(rows)} ({core_count} core, {len(rows) - core_count} native)")
    print(f"Rows listing more than one destination: {sum(len(r['new']) > 1 or len(r['android']) > 1 for r in rows)}")
    print(f"Wrote {args.out}")


if __name__ == "__main__":
    main()
