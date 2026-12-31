// Mengambil soal kuis ke quiz.json, lalu mengunggah terjemahannya. Lihat docs/QuizLocalization.md.
import { existsSync, readFileSync, writeFileSync } from "node:fs";
import { applicationDefault, initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";

const FILE = "quiz.json";
const LANGS = ["en", "es", "ar"];
const LEVEL_FIELDS = ["title", "subtitle"];
const QUESTION_FIELDS = ["questionText", "options", "explanation"];

initializeApp({ credential: applicationDefault() });
const db = getFirestore();

const isEmpty = (v) => (Array.isArray(v) ? v.length === 0 : !v?.trim());
const emptyLike = (v) => (Array.isArray(v) ? [] : "");

function readTexts(data, fields) {
  const used = fields.filter((f) => data[f] !== undefined && !isEmpty(data[f]));
  const texts = { id: Object.fromEntries(used.map((f) => [f, data[f]])) };
  for (const lang of LANGS) {
    texts[lang] = Object.fromEntries(used.map((f) => [f, data[`${f}_${lang}`] ?? emptyLike(data[f])]));
  }
  return texts;
}

async function exportQuiz() {
  if (existsSync(FILE)) throw new Error(`${FILE} sudah ada. Pindahkan dulu supaya terjemahannya tidak tertimpa.`);
  const items = [];
  const levels = await db.collection("quiz_levels").orderBy("levelId").get();
  for (const level of levels.docs) {
    items.push({ path: level.ref.path, ...readTexts(level.data(), LEVEL_FIELDS) });
    const questions = await level.ref.collection("questions").orderBy("order").get();
    for (const q of questions.docs) items.push({ path: q.ref.path, ...readTexts(q.data(), QUESTION_FIELDS) });
  }
  writeFileSync(FILE, JSON.stringify(items, null, 2) + "\n");
  console.log(`${items.length} dokumen (${levels.size} level) disimpan ke ${FILE}`);
}

async function importQuiz() {
  const items = JSON.parse(readFileSync(FILE, "utf8"));
  const errors = [];
  const updates = [];
  for (const item of items) {
    const ref = db.doc(item.path);
    const current = (await ref.get()).data();
    const changes = {};
    for (const [field, original] of Object.entries(item.id)) {
      if (JSON.stringify(current?.[field]) !== JSON.stringify(original)) {
        errors.push(`${item.path}: "${field}" di Firestore sudah berubah, jalankan export lagi`);
      }
      for (const lang of LANGS) {
        const text = item[lang]?.[field];
        if (text === undefined || isEmpty(text)) continue;
        // Jawaban benar ditentukan dari posisinya, jadi jumlah pilihan harus sama
        if (Array.isArray(original) && (text.length !== original.length || text.some(isEmpty))) {
          errors.push(`${item.path}: ${field}_${lang} harus berisi ${original.length} pilihan`);
        }
        changes[`${field}_${lang}`] = text;
      }
    }
    if (Object.keys(changes).length > 0) updates.push([ref, changes]);
  }
  if (errors.length > 0) throw new Error(`Tidak ada yang diunggah:\n${errors.join("\n")}`);

  for (let i = 0; i < updates.length; i += 400) {
    const batch = db.batch();
    updates.slice(i, i + 400).forEach(([ref, changes]) => batch.update(ref, changes));
    await batch.commit();
  }
  console.log(`${updates.length} dokumen diperbarui`);
}

const commands = { export: exportQuiz, import: importQuiz };
const command = commands[process.argv[2]];
if (!command) {
  console.error("Pakai: npm run export  atau  npm run import");
  process.exit(1);
}
command().catch((e) => {
  console.error(e.message);
  process.exit(1);
});
