# Tutorial Supabase untuk Glyvia (P3)

Panduan ini menyiapkan project Supabase sampai gate P3 bisa diuji di HP: migrasi cloud, kunci publishable, akun Owner, upload offline, dan restore setelah reinstall.

> Aturan keamanan: hanya **publishable key** (`sb_publishable_...`) yang boleh masuk ke aplikasi. Jangan pernah menaruh **secret key** (`sb_secret_...`), `service_role`, password database, token, atau data kesehatan asli di chat, log, atau Git. Jika secret key sempat bocor, segera rotate di Dashboard.

## 1. Buat project Supabase

1. Masuk ke https://supabase.com/dashboard dan buat project baru (organisasi bebas, region terdekat, misalnya Singapore).
2. Simpan password database di password manager. Password ini hanya untuk CLI/migrasi, bukan untuk aplikasi.
3. Tunggu project selesai disiapkan.

## 2. Ambil Project URL dan publishable key

1. Buka tombol **Connect** di Dashboard, atau **Settings > API Keys**.
2. Salin dua nilai:
   - **Project URL**: `https://<project-ref>.supabase.co`
   - **Publishable key**: dimulai dengan `sb_publishable_...`
3. Jika project belum punya publishable key, buat di **Settings > API Keys**.
4. Jangan pakai legacy `anon` key (`eyJ...`) atau secret key (`sb_secret_...`) untuk aplikasi.

## 3. Terapkan migrasi database

File migrasi ada di:

```text
supabase/migrations/20261222052839_initial_schema.sql
```

Migrasi ini membuat 8 tabel, grant eksplisit untuk role `authenticated`, RLS di semua tabel, dan 16 policy.

Pilih salah satu cara. Cukup jalankan **satu kali** di project yang masih kosong.

### Cara A: SQL Editor (paling cepat, tanpa CLI)

1. Buka **SQL Editor > New query** di Dashboard.
2. Salin seluruh isi `supabase/migrations/20261222052839_initial_schema.sql`.
3. Klik **Run**.
4. Pastikan tidak ada error.

Jangan jalankan file yang sama dua kali; statement `create table` akan gagal karena objek sudah ada.

### Cara B: Supabase CLI (disarankan untuk perubahan berikutnya)

Install CLI jika belum ada. Di Windows dengan Scoop:

```powershell
scoop bucket add supabase https://github.com/supabase/scoop-bucket.git
scoop install supabase
```

Alternatif tanpa install global (butuh Node.js 20+):

```powershell
npx supabase --version
```

Lalu dari root repo Glyvia:

```powershell
supabase login
supabase link --project-ref <project-ref>
supabase db push --dry-run --remote
supabase db push --remote
```

`<project-ref>` adalah bagian URL Dashboard: `https://supabase.com/dashboard/project/<project-ref>`.

Saat `link`, CLI meminta password database. Jangan simpan password itu di file repo.

**Jangan jalankan `supabase db reset --remote`** pada project berisi data. Perintah itu menghapus database remote. Untuk mengecek status migrasi:

```powershell
supabase migration list --remote
```

## 4. Verifikasi schema dan RLS

Di SQL Editor, jalankan:

```sql
select tablename, rowsecurity
from pg_tables
where schemaname = 'public'
  and tablename in (
    'meter_readings', 'manual_readings', 'pens', 'insulin_doses',
    'events', 'targets', 'shares', 'device_tokens'
  )
order by tablename;
```

Hasil yang diharapkan: 8 baris, semuanya `rowsecurity = true`.

Cek policy:

```sql
select tablename, count(*) as policies
from pg_policies
where schemaname = 'public'
group by tablename
order by tablename;
```

Hasil yang diharapkan: total 16 policy. `meter_readings` punya 3 policy (select/insert owner dan select viewer), `device_tokens` punya 1, tabel lain masing-masing 2.

Aturan utama schema:

- `meter_readings` hanya bisa select dan insert; tidak ada update/delete.
- Unique `(owner_id, meter_serial, sequence_number, meter_time)` mencegah reading ganda.
- Viewer hanya bisa membaca data selama baris `shares` berstatus `active` dan `revoked_at is null`.
- `insulin_doses` hanya menerima `pen_id` milik Owner itu sendiri.

Test RLS lengkap ada di `supabase/tests/rls_test.sql` (55 assertion: owner, viewer, revoked viewer, stranger). Test ini sudah lulus di Postgres lokal; tidak perlu dijalankan di SQL Editor Supabase.

## 5. Isi konfigurasi aplikasi

Edit file `local.properties` di root repo (file ini sudah masuk `.gitignore`). Tambahkan:

```properties
SUPABASE_URL=https://<project-ref>.supabase.co
SUPABASE_PUBLISHABLE_KEY=sb_publishable_...
```

Atau set environment variable dengan nama yang sama. Environment variable diprioritaskan di atas `local.properties`.

Aturan validasi di aplikasi (`CloudConfig.isConfigured`):

- URL harus diawali `https://`.
- Key tidak boleh kosong.
- Key tidak boleh diawali `sb_secret_`.

Build ulang setelah mengubah konfigurasi karena nilainya menjadi `BuildConfig` saat build:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat -q assembleDebug
```

Atau jalankan langsung dari Android Studio.

Jangan commit `local.properties`. Jangan menyalin isinya ke chat atau issue.

## 6. Siapkan akun Owner

Hosted Supabase menyalakan konfirmasi email secara default.

Di aplikasi:

1. Buka aplikasi Glyvia > tombol **Cloud** di Home.
2. Jika muncul "Cloud backup is not set up in this build.", periksa lagi langkah 5 lalu rebuild.
3. Di layar Cloud, isi email dan password Owner.
4. Tekan **Create account**.
5. Jika muncul pesan "Check your email to confirm the account, then sign in.", buka link konfirmasi di email, lalu kembali ke aplikasi dan tekan **Sign in**.

Untuk uji lokal yang cepat, konfirmasi email bisa dimatikan sementara di Dashboard **Authentication > Auth Providers > Email > Confirm email**. Nyalakan lagi sebelum dipakai serius. Alternatif: buat user langsung di **Authentication > Users** dan pilih opsi auto-confirm bila tersedia.

Gunakan satu akun Owner per HP untuk gate P3. Alur Viewer ada di fase P4; lihat bagian 10.

## 7. Uji gate P3 di HP

Pasang APK debug di HP atau emulator, lalu ikuti urutan ini.

### A. Upload data lokal

1. Buat beberapa data di aplikasi, misalnya reading manual, dose insulin, atau event.
2. Buka **Cloud**, lalu tekan **Sign in** (atau **Create account**).
3. Setelah login, aplikasi menjalankan rekonsiliasi: data lokal masuk outbox lalu diunggah.
4. Kembali ke **Cloud**: status harus menunjukkan "All changes uploaded." dan "Last sync" terisi.
5. Di Dashboard **Table Editor**, cek tabel terkait (misalnya `manual_readings`, `pens`, `insulin_doses`, `events`, `targets`) berisi baris dengan `owner_id` akun Owner.

### B. Upload saat offline, sekali saja

1. Aktifkan mode pesawat di HP.
2. Tambah satu data baru di aplikasi, misalnya manual reading.
3. Buka **Cloud**: jumlah perubahan menunggu upload harus bertambah.
4. Matikan mode pesawat dan tunggu koneksi kembali.
5. Tekan **Sync now** atau tunggu WorkManager menjalankan upload otomatis.
6. Pastikan jumlah pending kembali 0 dan baris baru muncul **satu kali** di Table Editor. Tekan **Sync now** lagi untuk memastikan tidak ada duplikat.

### C. Restore setelah reinstall

1. Pastikan data sudah terunggah (pending 0).
2. Uninstall aplikasi, atau hapus data aplikasi dari Settings HP.
3. Install ulang APK yang sama.
4. Buka **Cloud**, sign in dengan akun Owner yang sama.
5. Pastikan data dari cloud kembali ke aplikasi. Restore fresh-install mengganti seed lokal dengan data cloud jika cloud berisi data.

## 8. Troubleshooting

| Gejala | Penyebab dan solusi |
|---|---|
| Layar Cloud menampilkan "Cloud backup is not set up in this build." | `SUPABASE_URL` atau `SUPABASE_PUBLISHABLE_KEY` kosong/salah, URL bukan `https://`, key diawali `sb_secret_`, atau build belum diulang. Periksa environment variable yang mungkin menimpa `local.properties`. |
| Sign up meminta cek email | Konfirmasi email aktif. Buka link di email lalu sign in, atau matikan sementara Confirm email untuk uji lokal. |
| `permission denied for table ...` | Migrasi belum diterapkan, grant belum ada, atau memakai key/role yang salah. Jalankan verifikasi langkah 4. Jangan memakai secret key di aplikasi. |
| `relation "public.xxx" does not exist` | Migrasi belum diterapkan atau terpasang di project yang salah. Cek `project-ref` dan jalankan ulang migrasi di project yang benar. |
| `Could not reach cloud` | Tidak ada internet, URL salah, atau URL berisi path seperti `/rest/v1`. Gunakan `https://<project-ref>.supabase.co`. |
| `Invalid login credentials` | Email/password salah atau user belum dikonfirmasi. Cek di Dashboard **Authentication > Users**. |
| Tiba-tiba diminta sign in lagi | Refresh token tidak valid atau sudah dirotasi. Sign in ulang. Aplikasi hanya menghapus sesi pada respons 400/401, bukan 429/5xx. |
| `Too many requests` / 429 | Rate limit Supabase. Tunggu lalu tekan **Sync now**; sesi tetap tersimpan. |
| Data tidak muncul setelah reinstall | Pastikan login dengan akun Owner yang sama, tabel cloud berisi baris, dan aplikasi benar-benar fresh install (data aplikasi dihapus). |

## 9. Checklist penutupan gate P3

- [ ] Project Supabase dibuat dan migrasi diterapkan tanpa error.
- [ ] 8 tabel aktif dengan RLS dan 16 policy.
- [ ] `local.properties` berisi URL HTTPS dan publishable key; build ulang berhasil.
- [ ] Akun Owner bisa sign up/sign in dari layar Cloud.
- [ ] Data lokal terunggah dan muncul di Table Editor.
- [ ] Data yang dibuat offline terunggah satu kali setelah koneksi kembali.
- [ ] Reinstall + sign in memulihkan data dari cloud.

Setelah semua tercentang, catat hasilnya di `docs/PROGRESS.md` dan verifikasi tidak ada secret di `git status` / diff.

## 10. P4 Sharing dan Viewer

Terapkan migrasi kedua setelah migrasi awal:

```text
supabase/migrations/20261222100000_sharing.sql
```

Cara A: buka **SQL Editor > New query**, salin seluruh isi file itu, lalu **Run**. Cara B: `supabase db push` dengan CLI yang sudah tersambung ke project. Jangan jalankan ulang migrasi awal.

### Uji gate P4 di dua HP

HP Owner:

1. Sign in akun Owner, pastikan data sudah tersinkron.
2. Buka **Cloud > Sharing > Create invite code**. Salin kode 10 karakter.

HP Viewer:

3. Install APK, buat akun Viewer dengan email berbeda dari Owner, lalu sign in.
4. Di **Cloud > Have an invite code?**, masukkan kode lalu tekan **Accept invite as Viewer**.
5. Pastikan aplikasi masuk Viewer mode: hanya ada tab Viewer, Emergency, Cloud; data Owner terlihat; tidak ada form tambah/edit.
6. Uji API: dengan token akun Viewer, kirim INSERT/UPDATE/DELETE ke tabel Owner (misalnya `manual_readings`) lewat REST API. Harus ditolak RLS. Jangan mencatat token di log atau Git.
7. HP Owner: **Cloud > Refresh status**, pastikan "Viewer connected.", lalu **Revoke Viewer access** dan konfirmasi.
8. HP Viewer: **Refresh data** di tab Viewer. Harus muncul "Viewer access revoked" dan cache data hilang.
9. HP Owner: buat kode baru, Viewer masukkan lagi, dan data muncul kembali.

Checklist penutupan gate P4:

- [ ] Migrasi `20261222100000_sharing.sql` diterapkan tanpa error.
- [ ] Owner bisa membuat kode dan Viewer bisa menerima.
- [ ] Viewer melihat readings, insulin, carbs, shared notes, data age, dan emergency card; known limit tampil.
- [ ] Viewer ditolak saat menulis ke API (RLS).
- [ ] Revoke menghentikan akses Viewer dan menghapus cache Viewer.
- [ ] Kode yang belum dipakai saat revoke tidak bisa dipakai lagi.

## 11. P5 Auto sync dan alert

Terapkan migrasi P5 setelah migrasi awal dan migrasi sharing:

```text
supabase/migrations/20261223100000_alerts.sql
supabase/migrations/20261223110000_alert_service_role.sql
supabase/migrations/20261223120000_reading_notifications.sql
```

Jika `20261223100000_alerts.sql` sudah pernah dijalankan, cukup jalankan migrasi yang belum diterapkan. `20261223110000_alert_service_role.sql` memberi role `service_role` akses yang dibutuhkan Edge Function dan memuat ulang schema cache PostgREST. `20261223120000_reading_notifications.sql` mengizinkan level `normal` di `alert_deliveries`.

Cara A: buka **SQL Editor > New query**, salin seluruh isi file itu, lalu **Run**. Cara B: `supabase db push` dengan CLI. Jangan jalankan ulang migrasi sebelumnya. Migrasi ini membuat `alert_settings`, `alert_deliveries`, RLS, dan policy owner untuk alert settings.

### 11.1 Siapkan Firebase

1. Buat project Firebase, lalu tambahkan aplikasi Android dengan package `app.glyvia`.
2. Buka **Project settings > General > Your apps**, salin nilai Android app:
   - API key
   - App ID
   - Project ID
   - Messaging sender ID
3. Tambahkan ke `local.properties` (jangan commit file ini):

```properties
FIREBASE_API_KEY=...
FIREBASE_APP_ID=...
FIREBASE_PROJECT_ID=...
FIREBASE_GCM_SENDER_ID=...
```

Aplikasi menginisialisasi Firebase dari empat nilai itu; `google-services.json` tidak diperlukan. Build ulang setelah mengubah nilainya.

4. Di **Project settings > Cloud Messaging**, pastikan Cloud Messaging API aktif.
5. Buat service account dengan akses Firebase Cloud Messaging API dan unduh JSON key-nya. Simpan file itu sebagai secret; jangan paste ke chat, log, atau Git.

### 11.2 Deploy Edge Function dan secret

Dari root repo, deploy function `notify-alert` tanpa verifikasi JWT Supabase (function memakai secret webhook sendiri):

```powershell
npx supabase functions deploy notify-alert --no-verify-jwt
```

Tambahkan dua secret di **Supabase Dashboard > Edge Functions > Secrets** (disarankan agar JSON service account tidak salah quoting di PowerShell):

- `WEBHOOK_SECRET`: string acak panjang buatan sendiri.
- `FCM_SERVICE_ACCOUNT`: seluruh isi JSON service account Firebase.

`SUPABASE_URL` dan `SUPABASE_SERVICE_ROLE_KEY` disediakan otomatis oleh Supabase. Jangan pernah menaruh secret itu di aplikasi atau Git.

Function akan:

- menolak request tanpa header `x-webhook-secret` yang cocok;
- mengabaikan control reading, reading voided, reading tidak valid, dan reading lebih dari 30 menit saat event masuk (backfill tidak dikirim);
- mengirim notifikasi untuk semua reading baru yang masih fresh: low (<70 atau status `lo`), normal, dan very high (> threshold, default 250, atau status `hi`);
- mengirim hanya ke Viewer dengan share aktif, sekali per reading lewat klaim unik di `alert_deliveries` (level `low`, `normal`, atau `very_high`);
- mengirim FCM data-only prioritas tinggi berisi level, nilai, status, sumber, dan waktu reading; aplikasi menyusun teks notifikasi dengan nilai dan sumber, terlihat di lock screen bila diizinkan sistem.

### 11.3 Pasang database webhook

Di **Supabase Dashboard > Database > Webhooks**, buat dua webhook dengan pengaturan sama:

| Table | Events | Method | URL |
|---|---|---|---|
| `meter_readings` | Insert | POST | `https://<project-ref>.supabase.co/functions/v1/notify-alert` |
| `manual_readings` | Insert | POST | `https://<project-ref>.supabase.co/functions/v1/notify-alert` |

Tambahkan header:

```text
x-webhook-secret: <WEBHOOK_SECRET>
```

Jika secret salah, function mengembalikan 401. Jangan membuat webhook untuk update/delete.

### 11.4 Uji gate P5 di dua HP

HP Owner:

1. Sign in, buka **Cloud > Alerts**, ubah very high threshold bila perlu (default 250), lalu **Save threshold**. Cek baris `alert_settings` di Table Editor.
2. Catat reading manual rendah sintetis, misalnya 65 mg/dL.

HP Viewer:

3. Sign in atau accept invite, buka **Cloud > Urgent alerts**, lalu tekan **Allow notifications** dan izinkan notifikasi di Settings HP.
4. Cek baris `device_tokens` berisi akun Viewer. Tutup aplikasi Viewer, lalu reboot HP Viewer.
5. Minta Owner mencatat reading rendah lagi (atau pakai reading langkah 2 setelah webhook aktif). Notifikasi harus masuk satu kali, lock screen menampilkan sumber dan nilai (atau LO/HI), dan data muncul saat aplikasi dibuka. Ulangi untuk reading normal dan very high; Owner juga harus menerima notifikasi lokal untuk setiap reading baru.
6. Uji backfill: masukkan reading sintetis dengan `measured_at` atau `meter_time` lebih dari 30 menit lalu. Tidak boleh ada notifikasi; reading tetap terlihat setelah Viewer refresh.
7. Uji duplikat: kirim ulang event webhook untuk reading yang sama. Tidak boleh ada notifikasi kedua.
8. Uji gagal sync: aktifkan mode pesawat di HP Owner, catat perubahan baru, lalu jalankan sync. Owner harus melihat notifikasi "Cloud sync failed" dan pesan error di layar Cloud. Perubahan tetap lokal; setelah online dan **Sync now**, error hilang.
9. Uji background meter: pair meter di HP Owner, pastikan notifikasi persisten "Meter sync active" muncul, lalu swipe app dari recents dan cek meter. Reading baru harus masuk dan notifikasi Owner/Viewer muncul. Ulangi setelah reboot. Catat bahwa Android force-stop penuh dan OEM battery killer dapat menghentikan service/FCM; ini batasan platform. Perilaku BLE background tetap UNVERIFIED sampai diuji di meter asli.

Checklist penutupan gate P5:

- [ ] Migrasi `20261223100000_alerts.sql`, `20261223110000_alert_service_role.sql`, dan `20261223120000_reading_notifications.sql` diterapkan tanpa error.
- [ ] Firebase config dan Edge Function secrets terpasang tanpa masuk Git.
- [ ] Webhook untuk `meter_readings` dan `manual_readings` aktif.
- [ ] Reading rendah, normal, dan very high mencapai Owner dan Viewer tepat satu kali; lock screen menampilkan nilai dan sumber.
- [ ] Reading backfill lebih dari 30 menit tidak mengirim notifikasi.
- [ ] Notifikasi masuk saat aplikasi Viewer tertutup dan setelah reboot.
- [ ] Foreground service meter dimulai saat app dibuka, setelah pairing, dan setelah reboot; perilaku background diuji di meter asli (UNVERIFIED sampai diuji).
- [ ] Owner mendapat pemberitahuan saat sync gagal.
