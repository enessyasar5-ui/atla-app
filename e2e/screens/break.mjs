// Can the scenarios still see a mistake? Breaks the app on purpose, one thing at a time, in a copy. Every one must turn a scenario red.
//   node screens/break.mjs [part of a name]      --check: only look if the list still fits the code (a second)
import { readdirSync, readFileSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { FRONTEND, OUT, run, withCopy } from './versions.mjs';

const BREAKS = [
  { name: 'cancel sends nothing', scenario: '06', file: 'my-requests.tsx', find: 'onClick={() => onCancel(request.id)}', put: 'onClick={() => undefined}' },
  { name: 'the code for the driver is not shown', scenario: '07a', find: '<PassengerBoardingPin pin={request.boardingPin} />', put: 'null' },
  { name: 'the passenger sees where the driver comes from', scenario: '04a', find: 'cropRouteBetween(fullPath, snappedPickup, snappedDropoff)', put: 'fullPath' },
  { name: 'the position goes out ten times as often', scenario: '17', find: 'const EVERY = 4000;', put: 'const EVERY = 400;' },
  { name: 'the old number of seats does not come back', scenario: '15', find: "if (ctx?.prev) queryClient.setQueryData(['transport', 'driver-routes'], ctx.prev);", put: 'void ctx;' },
  { name: 'nobody hears that the driver left the road', scenario: '07a', find: 'driverOffRoute: offRoute === true', put: 'driverOffRoute: false' },
  { name: 'home and work are mixed up', scenario: '02', find: 'const origin = toWork ? homeLocation : workLocation;', put: 'const origin = toWork ? workLocation : homeLocation;' },
  { name: 'the picker shows the place on the road, not the chosen one', scenario: '18a', find: "const latitude = target === 'home' ? profile.homeLatitude : profile.workLatitude;", put: "const latitude = target === 'home' ? profile.homeSnappedLatitude : profile.workSnappedLatitude;" },
  { name: 'the walking distance is ignored', scenario: '03a', find: 'onClick={() => onWalkRadius(opt.meters)}', put: 'onClick={() => onWalkRadius(walkRadius)}' },
  { name: 'another road than the chosen one is saved', scenario: '12a', find: 'selectedCandidateKey: candidate.candidateKey,', put: 'selectedCandidateKey: routeCandidates[0].candidateKey,' },
  { name: 'no connection looks like no drivers', scenario: '03c', find: "t('Sunucuya ulaşılamadı. İnternet bağlantını kontrol edip tekrar dene.')", put: "t('Bu hedef icin aktif surucu bulunamadi.')" },
  { name: 'the same passenger is shown twice', scenario: '14', find: 'prev.some((p) => p.intentId === intent.intentId)', put: 'prev.length > 50' },
  { name: 'no message about a new request', scenario: '13', find: "Notification.permission !== 'granted') return;", put: "Notification.permission !== 'denied') return;" },
  { name: 'a road on the map can not be touched', scenario: '11', find: "line.addListener('click', select);", put: 'void select;' },
  { name: 'Google Maps opens without the stops', scenario: '13', find: "params.set('waypoints', waypoints.join('|'));", put: 'void waypoints;' },
  { name: 'a slow old answer moves the place back', scenario: '18e', find: 'if (mine === choice.current) setPlace', put: 'if (mine) setPlace' },
  { name: 'one word is asked again and again', scenario: '18d', find: '  }, [text]);', put: '  });' },
  { name: 'after a tunnel nobody listens any more', scenario: '07c', find: 'if (ended) return;', put: 'if (ended || subscription) return;' },
  { name: 'the driver does not hear why it failed', scenario: '12b', find: '<DriverMessage text={message} onGone={clearMessage} />', put: 'null' },
  { name: 'after a cancel the old list stays', scenario: '06', find: '      driverSearch.forget();\n', put: '' },
  { name: 'a pin shows where the driver starts', scenario: '04a', find: "mk(snappedPickup, 'B', BRAND.ana);", put: "mk(snappedPickup, 'B', BRAND.ana); mk(fullPath[0], 'S', BRAND.ana);" },
  { name: 'Google Maps opens with only one stop', scenario: '13', find: "params.set('waypoints', waypoints.join('|'));", put: "params.set('waypoints', waypoints[0]);" },
  { name: 'a new request opens nothing', scenario: '13', find: '    onNewRequest();\n', put: '' },
  { name: 'a refused notification breaks the screen', scenario: '13b', find: 'void notify(notificationTitle,', put: 'new Notification(notificationTitle); void notify(notificationTitle,' },
  { name: 'after the ride the driver still listens', scenario: '16', find: '      stop();\n', put: '' },
  { name: 'a company ride is offered to everybody', scenario: '21b', find: "companyOnly: mode === 'corporate',\n    };", put: 'companyOnly: false,\n    };' },
  { name: 'a company search looks everywhere', scenario: '21', find: 'const context = resolveContext(mode);', put: "const context = 'INDIVIDUAL' as const; void mode; void resolveContext;" },
  { name: 'the middle of the city is saved as home', scenario: '02c', find: 'useState(initialLocation !== null)', put: 'useState(true)' },
  { name: 'the next person keeps the line of the last one', scenario: '20', find: 'if (state.token !== before.token) disconnectStomp();', put: 'void state; void before;' },
  { name: 'without the map no position goes out', scenario: '09c', find: 'if (!navigator.geolocation) return undefined;', put: 'if (!navigator.geolocation || !window.google) return undefined;' },
  { name: 'the search for events knows no capital letters', scenario: '23', find: "value!.toLocaleLowerCase('tr-TR').includes(query)", put: 'value!.includes(query)' },
  { name: 'coming by car is not told to the server', scenario: '24', find: 'if (byCar) params.byCar = true;', put: 'void byCar;' },
  { name: 'money that waits is not shown', scenario: '25', find: 'done.pendingRefundAmount && done.pendingRefundAmount > 0', put: 'false' },
  { name: 'the event loses its place on the way to the ride', scenario: '26', find: 'navigate(`/transport?to=${ride.destinationLatitude},${ride.destinationLongitude}`)', put: "navigate('/transport')" },
  { name: 'company mode fails without a reason', scenario: '27', find: "code === 'COMPANY_MEMBERSHIP_REQUIRED';", put: "code === 'X';" },
  { name: 'taking back a deletion asks for it again', scenario: '28', find: "api.delete('/api/privacy/deletion')", put: "api.post('/api/privacy/deletion')" },
  { name: 'after the ride the screen still listens to the driver', scenario: '07a', find: 'try { subscription?.unsubscribe(); } catch { /* bağlantı zaten yok */ }', put: 'void subscription;' },
];

const read = (file) => readFileSync(file, 'utf8').replaceAll('\r\n', '\n');
const files = (folder) => readdirSync(folder, { recursive: true, withFileTypes: true })
  .filter((item) => item.isFile() && /\.tsx?$/.test(item.name)).map((item) => path.join(item.parentPath, item.name));

/** The one file that has the text, once. The text goes stale when somebody writes that place again. */
function place(folder, { file = '', find }) {
  const hits = files(path.join(folder, 'src')).filter((name) => name.endsWith(file) && read(name).includes(find));
  return hits.length === 1 && read(hits[0]).split(find).length === 2 ? hits[0] : null;
}

const stale = BREAKS.filter((item) => !place(FRONTEND, item));
stale.forEach(({ name, find }) => console.log(`STALE   ${name}\n        this text must be there exactly once: ${find.trim()}`));

let missed = stale.length;
const chosen = process.argv.includes('--check') || stale.length ? [] : BREAKS.filter(({ name }) => name.includes(process.argv[2] ?? ''));
for (const item of chosen) {
  const { name, scenario, find, put } = item;
  const { ok, text } = withCopy(null, (copy) => {
    const file = place(copy, item);
    writeFileSync(file, read(file).split(find).join(put));
    return run({ SCREENS_FRONTEND: copy, SCREENS_APP: path.join(OUT, 'app-broken') }, ['-g', ` ${scenario} `]);
  });
  const caught = !ok && /\n\s+1 failed/.test(text); // a build that fails is not a scenario that sees the mistake
  if (!caught) missed += 1;
  const why = text.split('\n').find((line) => line.includes(`Error: ${scenario} step`))?.trim().slice(7, 150) ?? text.slice(-400);
  console.log(`${caught ? 'caught' : 'MISSED'}  ${name}\n        ${why}`);
}
console.log(chosen.length ? `${chosen.length - missed} of ${chosen.length} caught` : `${BREAKS.length} breaks, ${stale.length} stale`);
process.exitCode = missed ? 1 : 0;
