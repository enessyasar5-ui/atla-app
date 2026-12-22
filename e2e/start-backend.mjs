// Uçtan uca testler için backend'i AYRI bir test veritabanıyla (social_db_e2e, her açılışta sıfırdan) başlatır.
// Playwright bunu kendisi çağırır (playwright.config.ts → webServer). Elle: node e2e/start-backend.mjs
//
// - Önce `.\scripts\maven.ps1 -DskipTests package` ile jar üretilmiş olmalı (CI bunu kendisi yapar).
// - Çalışma klasörü e2e/ → kökteki .env (gerçek Google/push anahtarları) OKUNMAZ; dış servisler kapalı.
// - MySQL parolası: APP_TEST_DB_PASSWORD, yoksa APP_DB_PASSWORD, yoksa kökteki .env'den APP_DB_PASSWORD
//   (değer ekrana yazılmaz).
import { spawn } from 'node:child_process';
import mysql from 'mysql2/promise';
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const root = join(here, '..');
const target = join(root, 'target');

const jar = existsSync(target)
  ? readdirSync(target).find((name) => /^social-.*\.jar$/.test(name) && !name.endsWith('-plain.jar'))
  : undefined;
if (!jar) {
  console.error('Backend jar bulunamadı. Önce:  .\\scripts\\maven.ps1 -DskipTests package');
  process.exit(1);
}

function dbPasswordFromDotEnv() {
  const file = join(root, '.env');
  if (!existsSync(file)) return '';
  const line = readFileSync(file, 'utf8').split(/\r?\n/).find((l) => l.startsWith('APP_DB_PASSWORD='));
  return line ? line.slice('APP_DB_PASSWORD='.length).trim().replace(/^"|"$/g, '') : '';
}

const port = process.env.E2E_BACKEND_PORT ?? '8091';
const env = {
  ...process.env,
  APP_PORT: port,
  APP_DB_URL: process.env.APP_TEST_DB_URL
    ?? 'jdbc:mysql://localhost:3306/social_db_e2e?createDatabaseIfNotExist=true&useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true',
  APP_DB_USERNAME: process.env.APP_TEST_DB_USERNAME ?? 'root',
  APP_DB_PASSWORD: process.env.APP_TEST_DB_PASSWORD ?? process.env.APP_DB_PASSWORD ?? dbPasswordFromDotEnv(),
  APP_JPA_DDL_AUTO: 'validate',
  APP_SEED_DEMO_DATA_ENABLED: 'true',
  APP_SEED_TRANSPORT_DEMO_ENABLED: 'true',
  APP_SEED_DEMO_ADMIN_ENABLED: 'true',
  APP_JWT_SECRET: 'e2e-tests-only-secret-0123456789-abcdefghijklmnopqrstuvwxyz-0123',
  // Dış servisler kapalı: ücretsiz, kotasız, her seferinde aynı sonuç
  APP_GOOGLE_MAPS_API_KEY: '',
  APP_GOOGLE_ROUTES_API_KEY: '',
  APP_GOOGLE_ROADS_API_KEY: '',
  APP_GOOGLE_PLACES_API_KEY: '',
  APP_PUSH_VAPID_PUBLIC_KEY: '',
  APP_PUSH_VAPID_PRIVATE_KEY: '',
  // Testler gece çalışınca da aynı sonucu versin (gece kuralını NightRuleTest ve OwnStopIT sınar)
  APP_NIGHT_FROM: '00:00',
  APP_NIGHT_UNTIL: '00:00',
  APP_CORS_ALLOWED_ORIGINS: 'http://localhost:*',
  APP_PUBLIC_BASE_URL: `http://localhost:${process.env.E2E_FRONTEND_PORT ?? '5174'}`,
};

// Her çalışmada sıfırdan: test veritabanını sil, tabloları uygulamanın kendi migration'ları kursun.
const dbUrl = new URL(env.APP_DB_URL.replace(/^jdbc:/, ''));
const database = dbUrl.pathname.slice(1);
if (!/^\w+_e2e$/.test(database)) {
  console.error(`Yalnızca *_e2e veritabanı silinebilir, bu değil: ${database}`);
  process.exit(1);
}
const connection = await mysql.createConnection({
  host: dbUrl.hostname,
  port: Number(dbUrl.port || 3306),
  user: env.APP_DB_USERNAME,
  password: env.APP_DB_PASSWORD,
});
await connection.query(`DROP DATABASE IF EXISTS \`${database}\``);
await connection.end();

const child = spawn('java', ['-Xmx512m', '-jar', join(target, jar)], { cwd: here, env, stdio: 'inherit' });
const stop = () => child.kill();
process.on('SIGINT', stop);
process.on('SIGTERM', stop);
child.on('exit', (code) => process.exit(code ?? 0));
