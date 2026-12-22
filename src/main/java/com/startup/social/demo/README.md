# demo

Demo accounts (password `123456`), one company, events, stops and one running ride. For local work and tests.

- **Turn on:** `APP_SEED_DEMO_DATA_ENABLED=true`, and for the ride also `APP_SEED_TRANSPORT_DEMO_ENABLED=true`. All are off by default. When they are off, nothing in this package runs. CI checks that the demo login fails then.
- **Admin account:** `APP_SEED_DEMO_ADMIN_ENABLED=true` also creates `yonetici@ornek-sirket.example`. Everybody knows its password, so never turn it on when other people can open the app.
- **Contract:** `DemoData.run` can run at every start. It adds no account, event or stop twice. It ends the old demo ride and starts a new one.
- **Tests:** `DemoDataIT`. Other tests and the browser tests use these accounts too.
- **Needs:** the repositories of the app, and the subscription plans from the database migration `V2`.
- **To replace it:** delete the package and write it again until `DemoDataIT` is green. The app itself never uses it.
- **Weak:** it writes directly into the tables of the other parts. When the modules have interfaces, it should use them.
