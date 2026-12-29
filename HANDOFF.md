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
| T1 | Engine: 4 strategi, frame SSE, error 400/409 | — | `backend/**/inventory`, `simulation`, `api` | `mvn test` | TODO |
| T2 | Checkout PostgreSQL + idempotency | T1 | `backend/**/checkout`, `db/migration` | `mvn verify` | TODO |
| T3 | Benchmark + load test dua instance | T1, T2 | `backend/**/benchmark`, `scripts/`, `docs/results/` | JSON hasil run | TODO |
| T4 | Frontend: pecah komponen, pembanding, replay | T1 | `frontend/` | `npm test && npm run build` | TODO |
| T5 | Docker Compose + CI + Pages workflow | T2, T4 | `docker-compose.yml`, `**/Dockerfile`, `.github/` | CI hijau | TODO |
| T6 | README, docs, ADR, landing page | T3, T4 | `README.md`, `docs/`, `site/` | cek di browser | TODO |
| T7 | Publikasi GitHub + Pages | T5, T6, izin pemilik | — | URL publik | TODO |

## Titik lanjut
Belum ada.

## Decision Log (append-only)
- 2026-12-29 — UI memakai snapshot server, bukan hitungan event: sebelumnya berakhir 2.458/2.100.
- 2026-12-29 — PostgreSQL ada di profile `postgres`; demo in-memory tetap jalan tanpa database.
- 2026-12-29 — Demo publik memutar rekaman run JVM asli karena GitHub Pages tidak bisa menjalankan Java.

## Log
