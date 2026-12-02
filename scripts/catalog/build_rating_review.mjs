import assert from "node:assert/strict";
import fs from "node:fs/promises";
import path from "node:path";
import { SpreadsheetFile, Workbook } from "@oai/artifact-tool";

const directory = process.argv[2];
const { title = "Notes générales 2026-2027", headers, tiers, rows } = JSON.parse(
  await fs.readFile(path.join(directory, "revue.json"), "utf8"),
);
const workbook = Workbook.create();
const sheet = workbook.worksheets.add("Joueurs");
const last = 6 + rows.length;
const body = sheet.getRange(`B7:R${last}`);
const correction = sheet.getRange(`P7:P${last}`);
const results = sheet.getRange(`Q7:R${last}`);
const header = sheet.getRange("B6:R6");
const colors = [
  ["#E5E7EB", "#374151"], ["#DBEAFE", "#1E3A8A"], ["#DCFCE7", "#14532D"],
  ["#F3E8FF", "#581C87"], ["#FEF3C7", "#78350F"],
];
const widths = [125, 202, 53, 142, 128, 180, 90, 123, 123, 130, 130, 142, 167, 224, 145, 145, 105];
const text = (value) => typeof value === "string" && value.startsWith("=") ? `'${value}` : value;

sheet.showGridLines = false;
sheet.getRange("A:A").format.columnWidth = 2.83203125;
sheet.getRange(`B2:R${last}`).format.font = { name: "Helvetica Neue", size: 10, color: "#203342" };
sheet.getRange(`B2:R${last}`).format.verticalAlignment = "center";
sheet.getRange("A6").values = [["x"]];
sheet.getRange("A6").format.font = { name: "Helvetica Neue", size: 10, color: "#9BAFBB" };
sheet.getRange("B2").values = [[title]];
sheet.getRange("B2").format.font = { name: "Helvetica Neue", size: 14, bold: true, color: "#233B50" };
sheet.getRange("B2:R2").format.borders = { bottom: { style: "thin", color: "#A7BDCB" } };
sheet.getRange("B3").values = [["Joueurs"]];
sheet.getRange("B5").values = [["Sources locales · profils et statistiques API-Football, positions consolidées et historique Coach"]];
sheet.getRange("B5").format.font.italic = true;
header.values = [headers];
header.format = {
  fill: "#233B50",
  font: { name: "Helvetica Neue", size: 10, bold: true, color: "#FFFFFF" },
  verticalAlignment: "center",
  horizontalAlignment: "center",
  rowHeight: 14,
  borders: { insideVertical: { style: "thin", color: "#FFFFFF" } },
};
sheet.getRange("P6").format.fill = "#79510F";

sheet.getRange(`B7:P${last}`).values = rows.map((row) => row.map(text));
body.format.rowHeight = 14;
for (const [index, width] of widths.entries()) {
  sheet.getRangeByIndexes(5, index + 1, rows.length + 1, 1).format.columnWidthPx = width;
}
sheet.getRange(`B7:B${last}`).setNumberFormat("@");
sheet.getRange(`I7:J${last}`).setNumberFormat("0.00");
sheet.getRange(`K7:L${last}`).setNumberFormat("#,##0");
correction.format.fill = "#FFF4CD";
correction.format.font = { name: "Helvetica Neue", size: 10, bold: true, color: "#174A89" };
correction.dataValidation = {
  rule: { type: "whole", operator: "between", formula1: 0, formula2: 100 },
  ignoreBlanks: true,
  errorAlert: { show: true, style: "stop", message: "Saisir une note entière de 0 à 100." },
};
results.formulas = rows.map((_, index) => {
  const row = index + 7;
  const rarity = tiers.slice(0, -1).reduceRight(
    (rest, [max, label]) => `IF(Q${row}<=${max},"${label}",${rest})`, `"${tiers.at(-1)[1]}"`,
  );
  return [`=IF(ISBLANK(P${row}),N${row},P${row})`, `=${rarity}`];
});
for (const [index, [, rarity]] of tiers.entries()) {
  const [fill, color] = colors[index];
  results.conditionalFormats.addCustom(`$R7="${rarity}"`, { fill, font: { color } });
}
const table = sheet.tables.add(`B6:R${last}`, true, "NotesJoueurs");
table.style = "TableStyleLight1";
table.showBandedRows = false;
table.showFilterButton = true;
sheet.freezePanes.freezeRows(6);

workbook.recalculate();
const displayed = results.values;
for (const [index, record] of rows.entries()) {
  const final = record[14] ?? record[12];
  assert.deepEqual(displayed[index], [final, tiers.find(([max]) => final <= max)[1]], record[0]);
}
const edited = sheet.getRange("P7");
edited.values = [[0]];
workbook.recalculate();
assert.deepEqual(sheet.getRange("Q7:R7").values, [[0, "Tkt"]]);
edited.values = [[92]];
workbook.recalculate();
assert.deepEqual(sheet.getRange("Q7:R7").values, [[92, "Goat"]]);
edited.values = [[rows[0][14]]];
workbook.recalculate();
assert.deepEqual(sheet.getRange("Q7:R7").values, [displayed[0]]);

const file = await SpreadsheetFile.exportXlsx(workbook);
await file.save(path.join(directory, "notes-generales-coach.xlsx"));
for (const [name, range] of [["profils", "A1:H12"], ["notes", "I6:R14"]]) {
  const image = await workbook.render({ sheetName: "Joueurs", range, scale: 1, format: "png" });
  await fs.writeFile(path.join(directory, `controle-${name}.png`), new Uint8Array(await image.arrayBuffer()));
}
