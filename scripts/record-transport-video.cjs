const fs = require('fs');
const path = require('path');
const { chromium } = require('playwright');

const APP_URL = 'http://localhost:5173';
const DRIVER_EMAIL = 'driver@ornek-sirket.example';
const PASSENGER_EMAIL = 'demo@ornek-sirket.example';
const PASSWORD = '123456';
const ROUTE_LABEL = 'Naldoken Merkez -> Ege Universitesi Hastane';
const OUTPUT_DIR = path.resolve(process.cwd(), 'artifacts', 'videos');
const OUTPUT_PATH = path.join(OUTPUT_DIR, 'transport-test-flow.webm');
const API_URL = 'http://localhost:8080';

function pause(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

async function apiJson(url, options = {}) {
  const response = await fetch(url, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...(options.headers ?? {}),
    },
  });

  if (!response.ok) {
    throw new Error(`${response.status} ${response.statusText} for ${url}`);
  }

  return response.json();
}

function departureTimeValue() {
  const date = new Date(Date.now() + 25 * 60 * 1000);
  date.setSeconds(0, 0);
  return date.toISOString().slice(0, 19);
}

async function prepareDriverRoute() {
  const login = await apiJson(`${API_URL}/api/auth/login`, {
    method: 'POST',
    body: JSON.stringify({
      email: DRIVER_EMAIL,
      password: PASSWORD,
    }),
  });

  const authHeaders = { Authorization: `Bearer ${login.token}` };
  const stops = await apiJson(`${API_URL}/api/stops?context=INDIVIDUAL`, { headers: authHeaders });
  const originStop = stops.find((stop) => stop.name === 'Naldoken Merkez');
  const destinationStop = stops.find((stop) => stop.name === 'Ege Universitesi Hastane');

  if (!originStop || !destinationStop) {
    throw new Error('Required transport stops were not found.');
  }

  await apiJson(`${API_URL}/api/routes`, {
    method: 'POST',
    headers: authHeaders,
    body: JSON.stringify({
      context: 'INDIVIDUAL',
      departureTime: departureTimeValue(),
      originStopId: originStop.id,
      destinationStopId: destinationStop.id,
      availableSeats: 2,
      companyOnly: false,
      notes: `${originStop.name} - ${destinationStop.name} paylasimli rota`,
    }),
  });
}

async function closePopup(popupPromise) {
  const popup = await popupPromise;
  if (!popup) {
    return;
  }

  await popup.waitForLoadState('domcontentloaded', { timeout: 10000 }).catch(() => null);
  await pause(1200);
  await popup.close().catch(() => null);
}

async function login(page, email) {
  await page.goto(`${APP_URL}/auth`, { waitUntil: 'networkidle' });
  await pause(900);
  await page.locator('input[placeholder="Email"]').fill(email);
  await page.locator('input[placeholder="Sifre"]').fill(PASSWORD);
  await Promise.all([
    page.waitForURL('**/profile'),
    page.getByRole('button', { name: 'Giris yap' }).click(),
  ]);
  await pause(1200);
}

async function ensureIndividualMode(page) {
  await page.getByRole('button', { name: 'Bireysel' }).click();
  await pause(1200);
}

async function openTransport(page) {
  await page.getByRole('link', { name: 'Ulasim' }).click();
  await page.waitForURL('**/transport');
  await pause(1500);
}

async function logout(page) {
  await page.getByRole('link', { name: 'Profil' }).click();
  await page.waitForURL('**/profile');
  await pause(900);
  const logoutButton = page.getByRole('button', { name: 'Cikis yap' });
  await logoutButton.scrollIntoViewIfNeeded();
  await pause(400);
  await Promise.all([
    page.waitForURL('**/auth'),
    logoutButton.click(),
  ]);
  await pause(1200);
}

async function selectRouteCard(page, routeLabel) {
  const card = page.locator('article').filter({ hasText: routeLabel }).last();
  await card.scrollIntoViewIfNeeded();
  await pause(500);
  await card.click();
  await pause(1000);
  return card;
}

async function openPreparedDriverRoute(page) {
  const routeCard = await selectRouteCard(page, ROUTE_LABEL);
  const popupPromise = page.waitForEvent('popup', { timeout: 15000 }).catch(() => null);
  await routeCard.getByRole('link', { name: "Google Maps'te ac" }).click();
  await closePopup(popupPromise);
  await pause(1200);
}

async function sendPassengerRequest(page) {
  const stopCard = page.locator('article').filter({ hasText: 'Naldoken Merkez' }).first();
  await stopCard.scrollIntoViewIfNeeded();
  await pause(500);
  const stopButton = stopCard.getByRole('button', { name: /Secili durak|Bu duragi sec/ });
  await stopButton.click();
  await pause(1200);

  const routeCard = await selectRouteCard(page, ROUTE_LABEL);
  await routeCard.getByRole('button', { name: 'Talep gonder' }).click();
  await page.getByText('talep gonderildi', { exact: false }).waitFor({ state: 'visible', timeout: 30000 });
  await pause(1800);

  await page.getByText('3. Taleplerim').scrollIntoViewIfNeeded();
  await pause(1500);
}

async function approvePassengerRequest(page) {
  await selectRouteCard(page, ROUTE_LABEL);
  const approvalSection = page.getByText('2. Gelen talepler');
  await approvalSection.scrollIntoViewIfNeeded();
  await pause(800);

  const approveButton = page.getByRole('button', { name: "Onayla ve Google Maps'i guncelle" }).first();
  const popupPromise = page.waitForEvent('popup', { timeout: 15000 }).catch(() => null);
  await approveButton.click();
  await closePopup(popupPromise);

  await page.getByText('Google Maps guncellendi', { exact: false }).waitFor({ state: 'visible', timeout: 30000 });
  await pause(2200);
}

async function main() {
  fs.mkdirSync(OUTPUT_DIR, { recursive: true });
  if (fs.existsSync(OUTPUT_PATH)) {
    fs.unlinkSync(OUTPUT_PATH);
  }

  await prepareDriverRoute();

  const browser = await chromium.launch({
    headless: false,
    slowMo: 200,
  });

  const context = await browser.newContext({
    viewport: { width: 430, height: 932 },
    recordVideo: {
      dir: OUTPUT_DIR,
      size: { width: 430, height: 932 },
    },
  });

  const page = await context.newPage();
  page.setDefaultTimeout(30000);
  const video = page.video();

  try {
    await login(page, DRIVER_EMAIL);
    await ensureIndividualMode(page);
    await openTransport(page);
    await openPreparedDriverRoute(page);
    await logout(page);

    await login(page, PASSENGER_EMAIL);
    await ensureIndividualMode(page);
    await openTransport(page);
    await sendPassengerRequest(page);
    await logout(page);

    await login(page, DRIVER_EMAIL);
    await ensureIndividualMode(page);
    await openTransport(page);
    await approvePassengerRequest(page);
    await pause(1500);
  } finally {
    await context.close();
    await browser.close();
  }

  const rawVideoPath = await video.path();
  fs.copyFileSync(rawVideoPath, OUTPUT_PATH);
  console.log(OUTPUT_PATH);
}

main().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
