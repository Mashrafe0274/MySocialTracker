# My Social Tracker

সব Social Media Followers এক জায়গায় — Telegram, X, YouTube, Facebook,
Instagram, TikTok ও Other Platform-এর Channel/Account-এর Follower Count
Track করার Android App।

- **Version:** 2.5 (versionCode 16)
- **Package:** `com.mashrafe.socialtracker`
- **Design:** Emerald + Gold, Dark / Mid / Light Theme, বাংলা / English
- **Tech:** Pure Java, no Gradle, SQLite, minSdk 26, targetSdk 34

## Features

- **v2.5 Backup একটাই File:** Backup Folder-এ এখন **একটাই**
  Backup File (`MySocialTracker-backup.json`) থাকে। Manual
  **Refresh Backup**, Data বদলালে Auto Backup আর প্রতিদিন
  **রাত ৯টার (Asia/Dhaka)** Auto Backup — প্রতিবার ওই একই
  File-এই Overwrite লেখা হয়; নতুন Timestamp File বা আলাদা
  `-prev` File তৈরি হয় না, কিছু Delete-ও হয় না, তাই Google
  Drive-এ বারবার নতুন File Upload-এর Notification আসার কথা
  নয়। সুরক্ষা: ওই একই File-এর ভেতরে **দুই Slot** — নতুন
  Backup এক Slot-এ, আগের ভালো Backup অন্য Slot-এ, দুটোতেই
  SHA-256 Checksum। লেখার আগে নতুন Data যাচাই, লেখার পর
  Read-back যাচাই; Fail হলে আগের File-এর লেখা ফিরিয়ে দেওয়া
  হয়, আর আগের ভালো Backup App-এর ভেতরেও সুরক্ষিত থাকে বলে
  Restore করা যায়। পুরোনো `-prev`/Timestamp Backup File
  থেকেও **Restore** কাজ করে (Migration; পুরোনো File
  Delete করা হয় না, নতুন করে আর তৈরি হবে না)। Restore
  (হ্যাঁ/না), Change Folder, Refresh, শেষ Backup-এর সময় আগের
  মতোই; Backup হলে Notification আসে না

- **v2.4 Developer Info:** আমার অন্য App তালিকা থেকে **My Theme**
  সরানো হয়েছে। বাকি **৮টি** App Serial অনুযায়ী আছে (নিজের App
  বাদে), **My Ramadan** এখন Serial **৯**

- **v2.3 Backup Folder ঠিক:** আগে **Google Drive** চাপলেও
  Folder বাছাই File Manager-এই খুলত (দুটি অপশনই একই
  Picker, শুরুর জায়গা বলা ছিল না)। এখন **Google Drive**
  চাপলে বাছাই সরাসরি Google Drive-এ খোলে (আগে Drive
  Folder বাছাই থাকলে ঠিক সেখানেই), **File Manager**
  চাপলে ফোনের Documents Folder-এ খোলে। Drive App না
  থাকলে সতর্কবার্তা, আর বাছাই করা Folder অন্য জায়গার
  হলে তা জানিয়ে দেওয়া হয়। Backup System আগের মতোই:
  দুটি অপশন, রাত ৯টায় Auto, Change/Refresh/Restore,
  শেষ সময়, Notification নেই, Corruption Guard,
  Permission সতর্কবার্তা

- **v2.2 Backup System:** Settings-এ দুটি অপশন — **File Manager**
  অথবা **Google Drive** Folder (System Folder Picker/SAF দিয়ে,
  App-এর ভেতরে Google Sign-in লাগে না)। প্রতিদিন **রাত ৯টায়
  (Asia/Dhaka)** App বন্ধ থাকলেও Auto Backup (Notification আসে
  না), Data বদলালেও Backup হয়। **Refresh Backup**, **Restore
  Backup** (হ্যাঁ/না Confirm), **Change Folder**, শেষ Backup-এর
  সময় ও সফল/ব্যর্থ অবস্থা দেখা যায়। Corruption Guard: নতুন
  Backup যাচাই (Checksum) + আগেরটি `-prev` কপি + লেখার পর
  Read-back যাচাই — খারাপ লেখায় ভালো Backup নষ্ট হবে না।
  Folder Permission বা Exact Alarm বন্ধ থাকলে Settings-এ
  সতর্কবার্তা। Update Popup ঠিক: Resume-এ ফিরে আসে (Later
  চাপলে ওই Version-এ আর বিরক্ত করে না, Back/Swipe-ও Later-এর
  মতোই), Download **Cancel** করলে Popup-এ ফিরে যায় ও পরেরবার
  আংশিক Download **Resume** হয়। সব Feature এখন এক তালিকায়
  (কোনো Tier/Premium উপস্থাপনা নেই)। Developer Info-তে
  **My Ramadan**সহ বাকি **৯টি** App Serial অনুযায়ী

- **v2.1 Predictive Back ঠিক:** Android 13+ ফোনে Back Gesture/বোতামে
  App বন্ধ হয়ে যাওয়ার সমস্যা ঠিক — এখন Predictive Back Callback
  (Manifest-এ `enableOnBackInvokedCallback`) দিয়ে System Back-ও একই
  নিয়মে চলে: যেকোনো Tab/Platform Tab/Account বিবরণ/Form/Profile/
  Settings/Developer Info/সব Feature পেজ থেকে Back চাপলে ঠিক আগের
  পেজেই ফেরা যায়, শুধু Home (All) পেজে History খালি থাকলেই App
  বন্ধ হয়। Splash-এ Back চাপলে Splash Skip হয়, বন্ধ হয় না;
  Password Lock ও প্রথমবারের Welcome-এর নিয়ম আগের মতোই
- **v2.0 Back Navigation ঠিক:** যেকোনো পেজ থেকে Back (ফোনের Back
  বোতাম/জেসচার ও উপরের ← তীর) চাপলে ঠিক আগের পেজেই ফেরা যায় —
  আগের Tab (Home/Accounts/Stats/Profile), Platform Tab, Account
  বিবরণ থেকে Edit-এ গেলে আবার বিবরণে, Developer Info থেকে সব
  Feature/Privacy-তে গেলে আবার Developer Info-তে, Welcome Intro-র
  আগের পেজে। শুধু Home (All) পেজে Back চাপলেই App বন্ধ হয়, অন্য
  কোনো পেজ থেকে নয়। Save/Delete/Restore-এর পর Back চাপলে শেষ করা
  Form বা মুছে ফেলা Account-এ ফেরে না; Password Lock থেকে Back-এ
  App-এর ভেতরে ঢোকা যায় না (আগের মতোই বন্ধ হয়), প্রথমবারের
  Welcome-এর প্রথম পেজ থেকে Back-এ Intro এড়িয়ে ভেতরে যাওয়া যায় না

- **v1.9 আমার অন্য App:** Developer Info পেজে নিজের App বাদে
  Developer-এর বাকি ৫টি App Serial অনুযায়ী Screenshot-এর মতো
  Dark-Green Card-এ — Rounded Logo, নাম, ছোট English পরিচিতি ও
  **Open Now** / Gaming App-এর জন্য **Play Now** Button। Button বা
  Card-এ চাপলেই GitHub-এর `releases/latest/download` Link খুলবে,
  তাই সবসময় Latest Version Download হবে; Link খুলতে না পারলে
  Toast-এ জানানো হবে। সব Theme-এ Card-এর লেখা পড়া যায়
- **v1.8 Welcome Splash:** প্রতিবার App খুললেই Logo, App-এর নাম
  (My Social Tracker) ও Welcome লেখাসহ Splash Screen — Progress Line
  ৪.৫ সেকেন্ডে ভরে, তারপর সুন্দর Transition-এ App-এ ঢোকে; Screen-এ
  Tap করলেই Skip। Splash-এর পর আগের Flowই থাকে: প্রথমবার Welcome
  Intro, Password Lock বসানো থাকলে Lock, নাহলে সরাসরি Home — Splash
  Lock এড়িয়ে যায় না। সব Feature পেজ (Normal কলাম), Welcome Intro-র
  তুলনামূলক তালিকা ও Developer Info-র Developer Build লাইনেও এটি
  উল্লেখ আছে
- **v1.7 Feature তুলনা:** সব Feature পেজে Normal (সাধারণ) বনাম
  Advanced (উন্নত) — দুই কলাম পাশাপাশি, প্রতিটি Feature-এর বিবরণসহ;
  Welcome Intro-র শেষ পেজেও সংক্ষিপ্ত দুই-কলাম তুলনা। এই App-এ কোনো
  Premium/Paid Feature নেই — দুই কলামের সব Featureই সবার জন্য Free,
  পেজে তা স্পষ্ট লেখা আছে। Dark/Mid/Light সব Theme-এ পড়া যায়,
  লেখা কাটে না (Wrap হয়)

- **v1.5:** Dashboard (সব Account এক নজরে), আজ/সপ্তাহ/মাস Graph,
  Goal Progress, Milestone (1K/10K…) ও হঠাৎ বাড়া-কমা Notification,
  দুটি Account তুলনা, Watchlist (অন্যের Account, নিজের মোটে নয়),
  আনুমানিক Page Value (৳, নিজের Rate বসানো যায়)
- **v1.5 Refresh:** Parallel (একসাথে ৫টি), একই Account দুবার Fetch
  নয়, Cancel বোতাম, Refresh-এর পর Result Popup নেই, Home-এ
  Pull-to-Refresh, কম Timeout, Manual/Background Overlap নয়
- **v1.5 নিরাপত্তা:** Restore আগে যাচাই + Atomic (খারাপ File-এ Data
  মুছবে না, আগের Backup `-prev` কপি থাকে), Password Lockout
  (বারবার ভুলে অপেক্ষা) + PBKDF2 Hash, X Public API (FxEmbed)
  Settings থেকে বন্ধ করা যায়, Update Download Cancel করা যায়

- Platform Tab (Home / Telegram / X / YouTube / Facebook / Instagram /
  TikTok / Other): প্রতিটির মোট, আজ / ৭ দিন / ৩০ দিনের পরিবর্তন
- Personal ও Business Category, আলাদা মোট + Grand Total
- Unlimited Account যোগ/Edit/Delete (Undo সহ), Platform Logo Canvas-এ আঁকা
- **v1.6 Link Prefix:** Account যোগ/Edit-এর Link ঘরে Platform অনুযায়ী
  প্রথম অংশ বসানোই থাকে (`https://t.me/`, `https://x.com/`,
  `https://www.youtube.com/@`, `https://www.facebook.com/`,
  `https://www.instagram.com/`, `https://www.tiktok.com/@`) — শেষে শুধু
  Username লিখলেই নাম, Profile ছবি ও Count Auto আসে; Platform বদলালে
  Username থেকে যায়, শুধু Prefix বদলায়; পুরো Link Paste-ও কাজ করে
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
- **Backup:** File Manager/Google Drive Folder বাছুন — Folder-এ
  একটাই Backup File, প্রতিবার ওই একই File-এ Overwrite (নতুন
  Timestamp/`-prev` File নয়), ভেতরে দুই Slot + Checksum
  Corruption Guard, প্রতিদিন রাত ৯টায় (Asia/Dhaka) App বন্ধ
  থাকলেও Auto Backup, Data বদলালে Backup, Refresh/Restore
  (হ্যাঁ/না)/Change Folder, শেষ সময় ও সফল/ব্যর্থ অবস্থা
- GitHub Releases Update: `Mashrafe0274/MySocialTracker`,
  Asset `MySocialTracker.apk`, প্রায় ১৫ মিনিট পরপর Check, প্রতি Version-এ
  একবার Notification, নিচ থেকে "What Is New In This Version" Popup
  (নম্বর দেওয়া বাংলা Changelog, GitHub-এ MSC1 Encoded — পাঠযোগ্য নয়),
  Update/Later, App-এর ভেতরেই Progressসহ Download (GitHub-এ Redirect নয়),
  Package/Version/Signature/Size যাচাই করে Install Prompt,
  Manual Check + Auto Toggle, Offline-এ নীরব
- প্রথমবার Welcome Intro Pages (Profile থেকে আবার দেখা যায়), তারপর
  Password/PIN Lock বসানো বা "No lock" বেছে নেওয়া; পুরনো Install-এ
  জোর করা হয় না (Default No Lock), Settings থেকে বসানো/বদলানো/তোলা
  (বর্তমান Password লাগবে), Auto-Lock সময় (না বসালে কখনো নয়),
  Password শুধু Salted Hash হিসেবে থাকে, ভুল Password-এ Error
- উপরের Bar-এ Profile Icon (চাপলেই Profile); Profile-এ ছোট Edit অপশন —
  এক পেজে নাম/Bio/Gallery থেকে ছবি (Photo Picker, File Manager নয়),
  সব এক Save-এ; শুরুতে সব ফাঁকা, কোনো Personal Example নেই
- Developer Info (Version, Developer Build ও বাকি ৮টি App-এর
  Logo/নাম/Open Now–Play Now Promotionসহ), Privacy Policy,
  Bug Report (whyitworks.science@gmail.com), সব Feature পেজ
  (এক তালিকায়; সবই Free)
- Home Widget: মোট Followers + আজকের পরিবর্তন, এক চাপে Count যোগ
- সব Data ফোনেই (Offline); Internet শুধু Public Count, Update ও
  Developer Info-র অন্য App Download Link-এর জন্য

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
