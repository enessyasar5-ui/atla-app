// Can the scenarios still see a mistake? Breaks the app on purpose, one thing at a time, in a copy. Every one must turn a scenario red.
//   node screens/break.mjs [part of a name]
import { readdirSync, readFileSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { OUT, run, withCopy } from './versions.mjs';

const BREAKS = [
  { name: 'cancel sends nothing', scenario: '06', file: 'my-requests.tsx', find: 'onClick={() => onCancel(request.id)}', put: 'onClick={() => undefined}' },
  { name: 'the code for the driver is not shown', scenario: '07a', find: '<PassengerBoardingPin pin={request.boardingPin} />', put: 'null' },
  { name: 'the passenger sees where the driver comes from', scenario: '04a', find: 'cropRouteBetween(fullPath, snappedPickup, snappedDropoff)', put: 'fullPath' },
  { name: 'the position goes out ten times as often', scenario: '17', find: 'lastPublishRef.current > 4000', put: 'lastPublishRef.current > 400' },
  { name: 'the old number of seats does not come back', scenario: '15', find: "if (ctx?.prev) queryClient.setQueryData(['transport', 'driver-routes'], ctx.prev);", put: 'void ctx;' },
  { name: 'nobody hears that the driver left the road', scenario: '07a', find: 'driverOffRoute: offRoute === true', put: 'driverOffRoute: false' },
  { name: 'home and work are mixed up', scenario: '02', find: 'const origin = toWork ? homeLocation : workLocation;', put: 'const origin = toWork ? workLocation : homeLocation;' },
  { name: 'the picker shows the place on the road, not the chosen one', scenario: '18a', find: "const latitude = target === 'home' ? profile.homeLatitude : profile.workLatitude;", put: "const latitude = target === 'home' ? profile.homeSnappedLatitude : profile.workSnappedLatitude;" },
  { name: 'the walking distance is ignored', scenario: '03a', find: 'onClick={() => onWalkRadius(opt.meters)}', put: 'onClick={() => onWalkRadius(walkRadius)}' },
  { name: 'another road than the chosen one is saved', scenario: '12a', find: 'selectedCandidateKey: candidate.candidateKey,', put: 'selectedCandidateKey: routeCandidates[0].candidateKey,' },
  { name: 'no connection looks like no drivers', scenario: '03c', find: "t('Sunucuya ulaşılamadı. İnternet bağlantını kontrol edip tekrar dene.')", put: "t('Bu hedef icin aktif surucu bulunamadi.')" },
  { name: 'the same passenger is shown twice', scenario: '14', find: 'prev.some((p) => p.intentId === intent.intentId)', put: 'prev.length > 50' },
  { name: 'no message about a new request', scenario: '13', find: "&& Notification.permission === 'granted'", put: "&& Notification.permission === 'denied'" },
  { name: 'a road on the map can not be touched', scenario: '11', find: "line.addListener('click', select);", put: 'void select;' },
  { name: 'Google Maps opens without the stops', scenario: '13', find: "params.set('waypoints', waypoints.join('|'));", put: 'void waypoints;' },
  { name: 'a slow old answer moves the place back', scenario: '18e', find: 'if (mine === choice.current) setPlace', put: 'if (mine) setPlace' },
  { name: 'one word is asked again and again', scenario: '18d', find: '  }, [text]);', put: '  });' },
  { name: 'after a tunnel nobody listens any more', scenario: '07c', find: 'if (ended) return;', put: 'if (ended || subscription) return;' },
  { name: 'the driver does not hear why it failed', scenario: '12b', find: '<DriverMessage text={message} onGone={clearMessage} />', put: 'null' },
  { name: 'after the ride the screen still listens to the driver', scenario: '07a', find: 'try { subscription?.unsubscribe(); } catch { /* bağlantı zaten yok */ }', put: 'void subscription;' },
];

const files = (folder) => readdirSync(folder, { recursive: true, withFileTypes: true })
  .filter((item) => item.isFile() && /\.tsx?$/.test(item.name)).map((item) => path.join(item.parentPath, item.name));

let missed = 0;
const chosen = BREAKS.filter(({ name }) => name.includes(process.argv[2] ?? ''));
for (const { name, scenario, file: only = '', find, put } of chosen) {
  const { ok, text } = withCopy(null, (copy) => {
    const hits = files(path.join(copy, 'src'))
      .filter((file) => file.endsWith(only) && readFileSync(file, 'utf8').includes(find));
    const parts = hits.length === 1 ? readFileSync(hits[0], 'utf8').split(find) : [];
    if (parts.length !== 2) throw new Error(`"${name}": the text to break must be there exactly once, found in ${hits.length} files`);
    writeFileSync(hits[0], parts.join(put));
    return run({ SCREENS_FRONTEND: copy, SCREENS_APP: path.join(OUT, 'app-broken') }, ['-g', ` ${scenario} `]);
  });
  const caught = !ok && /\n\s+1 failed/.test(text); // a build that fails is not a scenario that sees the mistake
  if (!caught) missed += 1;
  const why = text.split('\n').find((line) => line.includes(`Error: ${scenario} step`))?.trim().slice(7, 150) ?? text.slice(-400);
  console.log(`${caught ? 'caught' : 'MISSED'}  ${name}\n        ${why}`);
}
console.log(`${chosen.length - missed} of ${chosen.length} caught`);
process.exitCode = missed ? 1 : 0;
