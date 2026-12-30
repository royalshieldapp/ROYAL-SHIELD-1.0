# Royal Shield — monthly billing correction (2026-12-30)

Base: Android unified v1.5 branch, commit 6ad2970789e56133893663e50eed5d75ba98ce7f.

## Catalog contract

| Tier | Google Play product ID | Monthly auto-renewing base plan |
|---|---|---|
| Starter | 1starterpack | starter-monthly |
| Gold | gold_pack | gold-monthly |
| Ultimate | ultimate_pack | 3-ultimate-pack |

Query SUBS, select the matching monthly non-promotional offer and pass its returned token.
Display the real recurring price; never invent a price or grant access from a pending
payment. Do not create, rename or delete Play Console products. The previous INAPP IDs
remain restore-only; they are not offered for new purchases. Verified legacy purchases
continue to map to the corresponding tiers. Cache access only with the authenticated UID
and server-confirmed expiry; refresh on auth changes and expiration. Reconcile both
SUBS and legacy INAPP, never grant from local purchase data alone.

The embedded FastAPI verifier uses subscriptionsv2.get for monthly products. It
checks product/base-plan, state, expiration and Firebase account binding before
persisting the token hash. Cancellation retains access until the paid expiry; pending,
on-hold, paused, expired and mismatched products are denied. Legacy INAPP remains
separate. The Render service's independent repository requires the same route and
configuration before the Android app can successfully verify a purchase.

## Verification and blockers

- Embedded backend: 18 tests passed (including expired, pending, mismatched account,
  wrong plan, canceled-but-paid, restoration token replay, and catalog).
- Kotlin 2.2.10: core BillingManager, verification, adapter, feature gate, tier and
  catalog source compiled against actual Billing 8.0.0 / Firebase Auth SDK jars using
  compile-only PreferencesManager and BuildConfig boundaries. 8 JUnit catalog and
  presentation tests passed. This is not the full Android Gradle build.
- Full Gradle attempt failed to download Gradle 9.5.0 (network unavailable to JVM).
  This environment has no configured Android SDK or release signing setup.
- versionCode 8 replaces 7, which was previously used; verify Play Console before upload.
- No purchase, credentials, Play Console change, Render deployment, or main/master merge.

## Release gate

Before merging to release: compile and test the full signed candidate on the actual
Android toolchain; reconcile branch divergence deliberately; verify the backend on a
staging database, Firebase and Play publisher configuration; test licensed monthly
purchase, pending, acknowledged, restore after fresh installation and cancellation/
expiration. RTDN/refunds and production entitlement reconciliation are still release
gates; no claim of production readiness. Test upgrade/downgrade and prevent unintended
duplicate subscriptions before making plan changes available to existing subscribers.

### Integration readiness recorded after the initial commit

A read-only three-way merge simulation against master 735c385b3ecc7fa44fcf724bf692685e14d98c03 reported seven conflicts: app/build.gradle.kts; BillingRepository.kt (deleted on master), BillingVerification.kt, BillingManager.kt, PreferencesManager.kt, EntitlementStore.kt, SubscriptionManager.kt (deleted on master). Master also has an incompatible Billing 9.2.1/old INAPP catalog and debug premium override. Do not resolve by blindly taking either side. Merge only after the single-manager architecture is reconciled, release dependencies and full Android tests are checked. No actual merge was performed.

Follow-up safeguards: require a successful query of current Play subscriptions before launching checkout; block a second active or pending plan until explicit replacement is implemented. Filter HTTPX purchase URLs from logs because those URLs include the private purchase token. The core source compiled again against Play Billing 8.0.0, and 8 targeted JUnit tests passed.
