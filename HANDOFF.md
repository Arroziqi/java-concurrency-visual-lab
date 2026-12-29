# HANDOFF — Java Concurrency Visual Lab

> Baca di awal sesi, perbarui di akhir setiap task. Status di sini mengalahkan ingatan sesi mana pun.

## Protokol serah terima
1. **Mulai:** baca `AGENTS.md`, file ini, lalu `git log --oneline -10` dan `git status`. Cukup itu.
2. **Klaim:** ubah status task jadi `DOING(<nama agent>)` dan commit sebelum menulis kode.
3. **Batas:** ubah hanya file di kolom *Milik*. Dua task boleh paralel jika kolom *Butuh* sudah DONE dan *Milik* tidak beririsan.
4. **Selesai:** jalankan *Bukti*, commit, ubah status jadi `DONE`, tulis hasil nyatanya di Log.
5. **Konteks sekitar 80%:** berhenti di batas task, commit, isi *Titik lanjut*, lalu buka sesi baru dengan prompt di bawah.
6. **Macet:** tulis `BLOCKED: <alasan>`; jangan mengakali test.

Prompt sesi baru:
> Lanjutkan project ini. Baca AGENTS.md lalu HANDOFF.md, ambil task teratas yang TODO dan tidak terblokir, ikuti protokolnya. Jangan audit ulang repo.

## Papan task
| ID | Task | Butuh | Milik | Bukti | Status |
| -- | ---- | ----- | ----- | ----- | ------ |
| T1 | Engine: 4 strategi, frame SSE, error 400/409 | — | `backend/**/inventory`, `simulation`, `api` | `mvn test` | DONE |
| T2 | Checkout PostgreSQL + idempotency | T1 | `backend/**/checkout`, `db/migration` | `mvn verify` | DONE |
| T3 | Benchmark + load test dua instance | T1, T2 | `backend/**/benchmark`, `scripts/`, `docs/results/` | JSON hasil run | DONE |
| T4 | Frontend: pecah komponen, pembanding, replay | T1 | `frontend/` | `npm test && npm run build` | DONE |
| T5 | Docker Compose + CI + Pages workflow | T2, T4 | `docker-compose.yml`, `**/Dockerfile`, `.github/` | CI hijau | DONE |
| T6 | README, docs, ADR, landing page | T3, T4 | `README.md`, `docs/`, `site/` | cek di browser | DONE |
| T7 | Publikasi GitHub + Pages | T5, T6, izin pemilik | — | URL publik | DONE |

## Titik lanjut
Semua task selesai dan online. Tidak ada pekerjaan yang menggantung.
- Repo: https://github.com/Arroziqi/java-concurrency-visual-lab
- Showcase: https://arroziqi.github.io/java-concurrency-visual-lab/ (otomatis terbit saat `main` di-push)
- Task baru: tambah baris di papan (T8 dan seterusnya), isi *Milik* dan *Bukti*, baru mulai.
- Commit di repo ini memakai email noreply GitHub (sudah diatur di git config lokal).

## Cara menjalankan ulang (tanpa Docker)
- Postgres sementara: `export LC_ALL=C; initdb -D <dir> -U lab --auth=trust`, lalu `pg_ctl -D <dir> -o "-p 55432" -w start` dan `createdb -h 127.0.0.1 -p 55432 -U lab lab`. Tanpa `LC_ALL`, Postgres Homebrew gagal start.
- Integration test: `LAB_DB_URL=jdbc:postgresql://127.0.0.1:55432/lab mvn verify`.
- Rekam ulang demo: jalankan backend, lalu `node scripts/record-demo.mjs`.
- Benchmark in-memory: jalankan `main` di `StrategyBenchmark` dari IDE, argumen `docs/results/in-memory.json`.
- Setelah benchmark diulang, samakan angka di `README.md` dan `docs/concurrency.md`. Landing page membaca JSON otomatis.

## Decision Log (append-only)
- 2026-12-29 — UI memakai snapshot server, bukan hitungan event: sebelumnya berakhir 2.458/2.100.
- 2026-12-29 — PostgreSQL ada di profile `postgres`; demo in-memory tetap jalan tanpa database.
- 2026-12-29 — Demo publik memutar rekaman run JVM asli karena GitHub Pages tidak bisa menjalankan Java.

- 2026-12-29 — `FOR NO KEY UPDATE`, bukan `FOR UPDATE`: yang kedua deadlock dengan foreign key (terbukti lewat mutasi).
- 2026-12-29 — SSE ditutup saat `ContextClosedEvent`: `@PreDestroy` terlambat dan membuat shutdown menunggu 30 detik.
- 2026-12-29 — Beban kustom di demo publik memakai simulasi browser berlabel; beban default tetap rekaman JVM.

## Log
- 2026-12-29 — T1–T4, T6 selesai. Backend 35 test lolos (26 tanpa database, 9 integrasi), frontend 20 lolos, build lolos.
- 2026-12-29 — T5 ditulis; workflow dan image Docker belum pernah dijalankan.
- 2026-12-29 — T5 dan T7 selesai: CI (backend, frontend, compose) hijau, Pages online. Testcontainers dinaikkan ke 1.21.4 karena 1.20.6 ditolak Docker di runner. Frontend jadi 32 test.

## Ide berikutnya (belum disetujui)
- JMH untuk benchmark in-memory; metrik Micrometer; virtual thread sebagai pilihan pool.
