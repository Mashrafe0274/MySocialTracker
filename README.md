# My Social Tracker

সব Social Media Followers এক জায়গায় — Telegram, X, YouTube, Facebook,
Instagram, TikTok ও Other Platform-এর Channel/Account-এর Follower Count
Track করার Android App।

- **Version:** 1.0 (versionCode 1)
- **Package:** `com.mashrafe.socialtracker`
- **Design:** Emerald + Gold, Dark / Mid / Light Theme, বাংলা / English
- **Tech:** Pure Java, no Gradle, SQLite, minSdk 26, targetSdk 34

## Features

- Platform Tab (Home / Telegram / X / YouTube / Facebook / Instagram /
  TikTok / Other): প্রতিটির মোট, আজ / ৭ দিন / ৩০ দিনের পরিবর্তন
- Personal ও Business Category, আলাদা মোট + Grand Total
- Unlimited Account যোগ/Edit/Delete (Undo সহ), Platform Logo Canvas-এ আঁকা
- **Auto Fetch:** Telegram (`t.me/s/<username>`) ও YouTube Public Page থেকে
  Login/API Key ছাড়াই Count; X/Facebook/Instagram/TikTok-এ চেষ্টা হয়,
  Login/API লাগলে সৎভাবে জানিয়ে Manual Entry-তে পাঠায় — ভুয়া সংখ্যা নয়।
  Abbreviated Count (12.3K) "আনুমানিক" হিসেবে চিহ্নিত, Exact Manual
  Entry-র উপর বসে না।
- Auto Refresh ব্যবধান ১৫ মিনিট–২৪ ঘণ্টা (বন্ধও করা যায়), Background Check,
  Count বদলালে History Entry + Join/Leave Notification, শেষ Update সময়
  ও AUTO/MANUAL Badge প্রতিটি Account-এ
- Manual Count যেকোনো তারিখে, History Edit/Delete/Undo
- Account ও মোট Line Graph, Goal Progress, পরের Milestone
  (100, 500, 1K, 5K, 10K…), গড় Growth থেকে Goal-এর আনুমানিক দিন
- Best Grower, বড় বাড়া/কমা ও পুরনো Count-এর Alert, Search/Filter/Sort
- JSON Backup Export (SAF) / Import / Share + Auto Backup
- GitHub Releases Update: `Mashrafe0274/MySocialTracker`,
  Asset `MySocialTracker.apk`, MSC1 Encoded Changelog Popup,
  Notification, Manual Check + Auto Toggle (Repo না থাকলে ভদ্রভাবে জানায়)
- প্রথমবার Welcome Intro Pages (Profile থেকে আবার দেখা যায়)
- Profile (নাম/ছবি, শুরুতে ফাঁকা), Developer Info, Privacy Policy,
  Bug Report (whyitworks.science@gmail.com), সব Feature পেজ
- Home Widget: মোট Followers + আজকের পরিবর্তন, এক চাপে Count যোগ
- সব Data ফোনেই (Offline); Internet শুধু Public Count ও Update-এর জন্য

## Build

JDK 17 + Android SDK platform 34 + build-tools 34.0.0 লাগবে।
Locally `tools/` Symlink দিয়ে Step Counter App-এর Toolchain ব্যবহার হয়।

```bash
./build.sh
```

`debug.keystore` **Local Only** (gitignored) — একই Key দিয়ে Sign না করলে
Update Install হবে না, তাই Keystore Fileটি যত্নে রাখুন। `build.sh`-এ
Signer Certificate SHA-256 Pin করা আছে; Key বদলালে Build Fail করবে।

## Release (Update System)

GitHub Repo `Mashrafe0274/MySocialTracker`-এ Release বানান, Tag যেমন
`v1.1`, Asset হিসেবে ঠিক `MySocialTracker.apk` নামে APK Upload করুন।
Release Body-তে পাঠযোগ্য Changelog লিখবেন না — শুধু Encoded Block:

```
# <!--MSC1:BASE64-->
```

যেখানে BASE64 হলো নম্বর দেওয়া বাংলা Changelog লাইনগুলোর UTF-8 Base64:

```bash
python3 -c "import base64;print(base64.b64encode('1. প্রথম পরিবর্তন\n2. দ্বিতীয় পরিবর্তন'.encode()).decode())"
```

App এই Block Decode করে "What Is New In This Version" Popup-এ দেখায়;
GitHub পেজে কিছুই পড়া যায় না।

## Developer

Md. Mashrafe Fardoush — © 2026
