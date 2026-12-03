import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";

const script = fileURLToPath(new URL("build_rating_review.mjs", import.meta.url));

async function fixture(t) {
  const scratch = await fs.mkdtemp(path.join(os.tmpdir(), "coach-review-test-"));
  t.after(() => fs.rm(scratch, { recursive: true, force: true }));
  const trusted = path.join(scratch, "work");
  const outside = path.join(scratch, "work-neighbour");
  const review = path.join(trusted, "review");
  await fs.mkdir(review, { recursive: true });
  await fs.mkdir(outside);
  const run = (argument, extra = {}) => spawnSync(process.execPath, [script, argument], {
    encoding: "utf8",
    env: { ...process.env, TMPDIR: trusted, TEMP: trusted, TMP: trusted, COACH_CATALOG_ROOTS: "",
      OneDrive: "", OneDriveConsumer: "", OneDriveCommercial: "", ...extra },
  });
  return { outside, review, run };
}

test("refuse une sortie du répertoire autorisé et un préfixe similaire", async (t) => {
  const { outside, review, run } = await fixture(t);
  for (const candidate of [outside, `${review}${path.sep}..${path.sep}..${path.sep}work-neighbour`]) {
    const result = run(candidate);
    assert.equal(result.status, 1);
    assert.match(result.stderr, /hors des emplacements autorisés/);
  }
});

test("refuse un répertoire à la place du JSON et préserve tout fichier existant", async (t) => {
  const { review, run } = await fixture(t);
  await fs.mkdir(path.join(review, "revue.json"));
  assert.match(run(review).stderr, /doit être un fichier ordinaire/);
  for (const name of ["notes-generales-coach.xlsx", "notes-generales-coach.xlsx.inspect.ndjson",
    "controle-profils.png", "controle-notes.png"]) {
    const existing = path.join(review, name);
    await fs.writeFile(existing, "à conserver");
    const result = run(review);
    assert.equal(result.status, 1);
    assert.match(result.stderr, /existe déjà/);
    assert.equal(await fs.readFile(existing, "utf8"), "à conserver");
    await fs.unlink(existing);
  }
});

test("accepte une sous-arborescence OneDrive ou explicitement configurée", async (t) => {
  const { outside, run } = await fixture(t);
  const review = await fs.mkdtemp(path.join(outside, "review-"));
  await fs.mkdir(path.join(review, "revue.json"));
  for (const name of ["OneDrive", "COACH_CATALOG_ROOTS"]) {
    assert.match(run(review, { [name]: outside }).stderr, /doit être un fichier ordinaire/);
  }
});

test("refuse un dossier redirigé hors périmètre et un JSON symbolique", async (t) => {
  const { outside, review, run } = await fixture(t);
  const directoryLink = path.join(review, "external");
  await fs.symlink(outside, directoryLink, process.platform === "win32" ? "junction" : "dir");
  assert.match(run(directoryLink).stderr, /hors des emplacements autorisés/);
  const secret = path.join(outside, "input.json");
  await fs.writeFile(secret, "{}");
  try {
    await fs.symlink(secret, path.join(review, "revue.json"), "file");
  } catch (error) {
    if (error.code !== "EPERM") throw error;
    t.diagnostic("Lien symbolique fichier indisponible sur cet hôte Windows.");
    return;
  }
  assert.match(run(review).stderr, /doit être un fichier ordinaire/);
});
