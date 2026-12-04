# Itinera — App Privacy (Apple) and Data safety (Google) answers

Last checked: 4 December 2026.

This records what both stores currently declare and why. Keep it, the iOS privacy manifest
([PrivacyInfo.xcprivacy](../iosApp/iosApp/PrivacyInfo.xcprivacy)) and the privacy policy
([privacy-policy.html](privacy-policy.html), mirrored in the `itinera-privacy` repo) in step: when
the app starts collecting something new, update all four places.

## What the app collects

| Data | Where it goes | Why |
|---|---|---|
| Name, email | Firebase Auth and Firestore `users/{uid}` | Sign-in, profile, trip members |
| Phone, date of birth, postal address (optional) | Firestore profile | Shown to trip members; the city is also sent to Nera as the home city |
| Firebase user ID | Firestore keys; RevenueCat `app_user_id` | Account identity, purchases |
| Trips, activities, legs, notes, checklists | Firestore `trips/{tripId}` | Core app |
| Expenses and cost-splitting records | Firestore `expenses`, `payments` | Core app. Amounts only, no real payments |
| Photos, tickets, documents | Cloudinary (files), Firestore (records) | Core app. Documents can include ID photos if the user uploads them |
| Nera chats | Firestore `neraMessages`; sent to Anthropic through the Cloudflare Worker | AI trip planning |
| Nera usage counts, trip counts, Plus status | Cloudflare (Worker and D1) | Abuse limits, free-trip limit |
| Purchase record (Nera Plus) | RevenueCat, App Store, Google Play | One-time unlock |
| Feedback (message, category, images, email, user ID, optional app version and platform) | Google Apps Script to the support inbox | Customer support |
| Reports and blocks | Firestore `reports`, profile | Safety |
| Installation ID, device, OS and app details | Google Sign-In and Firebase SDKs on iOS; ML Kit on Android | Run, secure and measure those services. Not linked to the account |
| Rough location from IP address | Google Sign-In on iOS | Fraud prevention |

**Lookups without identity:** Photon (place search text), OpenFreeMap (map tiles), Open-Meteo
(city and dates), Google Places and Transitous (Nera search phrase, cities and date), Frankfurter
and ExchangeRate-API (currencies), Unsplash (destination term).

**Not collected:** GPS coordinates (the compass reads only the heading, on the device), contacts,
advertising IDs, card or bank details. There is no analytics or crash-reporting SDK (no Firebase
Analytics or Crashlytics).

**Deletion:** in the app (Settings → Account → Delete Account) and at
[delete-account.html](delete-account.html). Cloudinary files, Nera server records, RevenueCat
records, feedback and reports are removed on request by email, as the policy says.

---

## Apple: App Privacy

Published in App Store Connect (app 6807706225). No tracking for any type. Matches
`PrivacyInfo.xcprivacy`.

**Data Linked to You** — purpose App Functionality for all:

| Category | Type | Source |
|---|---|---|
| Contact Info | Name, Email Address, Phone Number, Physical Address | Profile |
| User Content | Photos or Videos | Trip and profile photos, feedback images |
| User Content | Other User Content | Trips, notes, checklists, Nera chats |
| User Content | Customer Support | Feedback form |
| Identifiers | User ID | Firebase user ID |
| Purchases | Purchase History | Nera Plus |
| Financial Info | Other Financial Info | Expenses and cost splitting |
| Location | Coarse Location | Google Sign-In's IP-based estimate, for fraud prevention |
| Other Data | Other Data Types | Date of birth |

**Data Not Linked to You:**

| Category | Type | Purpose | Source |
|---|---|---|---|
| Diagnostics | Other Diagnostic Data | Analytics | Firebase device, OS and app details |

**Privacy policy URL:** https://tonyaloysius18.github.io/itinera-privacy/

---

## Google Play: Data safety

Submitted 3 December 2026. It passed Google's quick checks and was in review when this was
written.

- Collects or shares required data types: **Yes**
- Encrypted in transit: **Yes**
- Users can request deletion: **Yes** (account and data deletion URLs point to
  [delete-account.html](delete-account.html))
- Sign-up methods: password and OAuth

| Category | Type | Shared | Notes |
|---|---|---|---|
| Personal info | Name, Email address, User IDs, Phone number | No | |
| Personal info | Address | No | Optional; Account management and App functionality (home city sent to Nera) |
| Personal info | Other info | No | Date of birth |
| Financial info | Purchase history | Yes | RevenueCat |
| Financial info | Other financial info | No | Expenses |
| Photos and videos | Photos | No | Includes feedback images |
| Files and docs | Files and docs | No | Tickets and documents |
| App activity | Other user-generated content | Yes | Nera chats to Anthropic; also covers feedback messages |
| App info and performance | Diagnostics | No | Required, Analytics. ML Kit performance figures and error codes |
| Device or other IDs | Device or other IDs | No | Required, Analytics. ML Kit installation identifiers |

The table lists only the purposes and optional flags that were checked in this pass. For the
rest, see Play Console.

**Privacy policy URL:** https://tonyaloysius18.github.io/Itinera/privacy-policy.html

---

## Open questions

- **Shared or processed?** Play marks purchase history and user content as shared (RevenueCat,
  Anthropic). If both only process data on Itinera's behalf, Google doesn't count it as sharing.
  If they do count, the user ID (RevenueCat) and the home city and travellers' first names
  (Anthropic) should be marked shared too. This depends on their contract terms, which haven't
  been checked.
- **Approximate location on Play:** not declared. The IP-based estimate is documented for
  Google's iOS sign-in only.
- **Nera chats on Play:** could also be declared as "Other in-app messages".
- **Android location permissions:** MapLibre adds precise and approximate location permissions
  that the app doesn't use. Removing them would match the form better.
