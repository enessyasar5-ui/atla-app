// Do the tests still guard the rules about money, privacy and rights? Breaks one rule at a time and runs the test that the page of the
// module names. The test must turn red. Runs in CI (.github/workflows/mutation.yml), because these tests need a database.
//   node scripts/break-server.mjs --check         only look if the list still fits the code
//   node scripts/break-server.mjs [part of a name]
// It changes files in src/ and puts them back. Don't run it on a folder with work that isn't committed.
import { spawnSync } from 'node:child_process';
import { readFileSync, writeFileSync } from 'node:fs';

const APP = 'src/main/java/com/startup/social/';
const REQUEST = 'transport/request/';
const BREAKS = [
  // money and seats
  { name: 'the last seat is sold twice', test: 'ConcurrencyIT', file: REQUEST, find: 'RouteOffer routeOffer = routes.lock(request.getRouteOfferId());', put: 'RouteOffer routeOffer = routes.find(request.getRouteOfferId());' },
  { name: 'finishing twice gives the points twice', test: 'ConcurrencyIT', file: REQUEST, find: '.ifPresent(routes::lock);', put: '.ifPresent(routes::find);' },
  { name: 'points without boarding', test: 'TransportIT', file: 'driver/', find: 'if (rideRequest.getPassengerBoardedAt() == null) {', put: 'if (false) {' },
  { name: 'a ride without a subscription', test: 'AccessControlIT,TransportIT,DriverIT', file: REQUEST, find: 'if (context != ContextType.COMPANY && subscriptions', put: 'if (false && subscriptions' },
  { name: 'a payment message without a signature', test: 'PaymentWebhookIT', file: 'payment/', find: 'return MessageDigest.isEqual(expected, provided);', put: 'return true;' },
  { name: 'a wrong amount is accepted', test: 'PaymentWebhookIT', file: 'payment/', find: 'paidPrice.compareTo(expected) != 0', put: 'false' },
  { name: 'the last place of an event is sold twice', test: 'ConcurrencyIT', file: 'event/ReservationService', find: 'eventRepository.findByIdForUpdate(eventId)', put: 'eventRepository.findById(eventId)' },
  { name: 'the invite reward comes for everybody again and again', test: 'ConcurrencyIT', file: 'feature/referral/', find: 'if (userRepository.markReferralRewarded(passenger.getId()) == 0) {', put: 'if (userRepository.markReferralRewarded(passenger.getId()) < 0) {' },
  // privacy
  { name: 'the driver sees the PIN', test: 'AccessControlIT', file: REQUEST, find: '&& rideRequest.getPassenger().getId().equals(viewer.getId())', put: '' },
  { name: 'everybody sees where the driver lives', test: 'DriverHomeIT', file: 'transport/offer/RouteOfferService', find: 'return views.forOthers(route);', put: 'return views.exact(route);' },
  { name: 'a request shows where the driver lives', test: 'DriverHomeIT', file: REQUEST, find: 'if (!isDriver && rideRequest.getStatus() != RideRequestStatus.APPROVED) {', put: 'if (false) {' },
  { name: 'the shared link shows the full name', test: 'AccessControlIT', file: 'feature/safety/', find: 'firstName(driver.getFullName()),', put: 'driver.getFullName(),' },
  { name: 'a ride is shared before the driver says yes', test: 'RideFeaturesIT,DriverHomeIT', file: 'feature/safety/', find: 'if (rideRequest.getStatus() != RideRequestStatus.APPROVED) {\n            throw new ConflictException("RIDE_NOT_APPROVED"', put: 'if (false) {\n            throw new ConflictException("RIDE_NOT_APPROVED"' },
  { name: 'a stop of somebody else can be used', test: 'AccountIT,DriverHomeIT', file: 'transport/stop/', find: 'if (stop.isTemporaryStop() && !ownedBy(stop, user)) {', put: 'if (false) {' },
  { name: 'after the deletion the data is still there', test: 'AccountIT', file: 'privacy/', find: 'modules.forEach(module -> module.forget(userId));', put: '' },
  // rights
  { name: 'the PIN can be guessed without end', test: 'AccessControlIT,ConcurrencyIT', file: REQUEST, find: 'if (attempts >= MAX_BOARDING_PIN_ATTEMPTS) {', put: 'if (false) {' },
  { name: 'the password can be guessed without end', test: 'AccountIT,AuthenticationSecurityIT', file: 'account/', find: 'if (!limiter.tryAcquire(pair, maxFailuresPerPair)) {', put: 'if (false) {' },
  { name: 'a passenger says yes to their own request', test: 'AccessControlIT', file: REQUEST, find: 'if (!isDriver) {\n                    throw new ForbiddenException("Only the route driver can approve', put: 'if (false) {\n                    throw new ForbiddenException("Only the route driver can approve' },
  { name: 'a company event is open for everybody', test: 'EventIT', file: 'event/EventService', find: '!event.getCompany().getId().equals(membership.getCompany().getId())', put: 'false' },
  { name: 'a blocked person is offered', test: 'PairingIT', file: 'transport/pairing/', find: 'blocked.contains(driverId) ? Fit.BLOCKED', put: 'false ? Fit.BLOCKED' },
  // where a car stops
  { name: 'a forbidden stop is accepted', test: 'OwnStopIT', file: 'transport/match/', find: 'if (own.verdict() == OwnStop.Verdict.FORBIDDEN) {', put: 'if (false) {' },
  { name: 'one person floods us with objections', test: 'OwnStopIT', file: 'transport/objection/', find: '>= MAX_PER_DAY', put: '>= 999' },
];

const listed = spawnSync('git', ['ls-files', APP], { encoding: 'utf8' }).stdout.split('\n').filter((file) => file.endsWith('.java'));
const read = (file) => readFileSync(file, 'utf8').replaceAll('\r\n', '\n');
const place = ({ file, find }) => {
  const hits = listed.filter((name) => name.startsWith(APP + file) && read(name).includes(find));
  return hits.length === 1 && read(hits[0]).split(find).length === 2 ? hits[0] : null;
};

const stale = BREAKS.filter((item) => !place(item));
stale.forEach(({ name, find }) => console.log(`STALE   ${name}\n        this text must be there exactly once: ${find}`));
let missed = stale.length;
const chosen = process.argv.includes('--check') || stale.length ? [] : BREAKS.filter(({ name }) => name.includes(process.argv[2] ?? ''));
for (const item of chosen) {
  const file = place(item);
  const before = readFileSync(file, 'utf8');
  let output;
  try {
    writeFileSync(file, read(file).split(item.find).join(item.put));
    const run = spawnSync('mvn', ['-B', '-ntp', 'verify', '-Pintegration', '-Dtest=NoUnitTests', '-Dsurefire.failIfNoSpecifiedTests=false', `-Dit.test=${item.test}`], { encoding: 'utf8', maxBuffer: 1 << 28 });
    output = `${run.stdout}${run.stderr}`;
  } finally {
    writeFileSync(file, before);
  }
  const red = [...output.matchAll(/\[ERROR\] {3}(\w+IT\.\w+)/g)].map(([, test]) => test); // a build that fails has no red test
  if (red.length === 0) missed += 1;
  console.log(`${red.length ? 'caught' : 'MISSED'}  ${item.name}\n        ${red.length ? [...new Set(red)].join(', ') : output.split('\n').filter((line) => /ERROR|Tests run/.test(line)).slice(0, 6).join('\n        ')}`);
}
console.log(chosen.length ? `${chosen.length - missed} of ${chosen.length} caught` : `${BREAKS.length} breaks, ${stale.length} stale`);
process.exitCode = missed ? 1 : 0;
