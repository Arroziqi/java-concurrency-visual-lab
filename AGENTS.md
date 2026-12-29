# AGENTS.md — aturan kerja untuk semua agent

**Baca berurutan: file ini → [HANDOFF.md](HANDOFF.md) → hanya file milik task yang kamu ambil.**
Jangan memindai ulang seluruh repo. Kalau HANDOFF tidak cukup untuk mulai, itu bug di HANDOFF: perbaiki.

## Tujuan project
Portofolio Java untuk recruiter dan engineer. Ceritanya satu kalimat: *mereproduksi overselling,
membandingkan solusinya, dan menjelaskan kapan masing-masing dipakai.* Fitur yang tidak
memperkuat cerita itu ditolak (tanpa Kafka, Kubernetes, microservices, login).

## Kontrak yang tidak boleh berubah diam-diam
| Kontrak | Sumber kebenaran | Pemakai |
| --- | --- | --- |
| Frame SSE `{elapsedMillis, snapshot, events}` | `backend/.../simulation/SimulationFrame.java` | `frontend/src/lib/types.ts`, rekaman demo, `browserSimulation.ts` |
| Nama strategi in-memory | `backend/.../inventory/StrategyType.java` | `frontend/src/lib/strategies.ts` |
| Nama strategi database | `backend/.../checkout/CheckoutStrategy.java` | `scripts/LoadTest.java`, docs |
| Skema database | `backend/src/main/resources/db/migration/` | `checkout/` |
| Angka benchmark | `docs/results/*.json` (hasil run nyata) | README, docs, `site/index.html` |

Mengubah kontrak = ubah sumber dan semua pemakainya dalam satu commit, lalu catat di Decision Log.

## Aturan
1. Angka di UI selalu dari `snapshot`, tidak pernah dihitung dari event.
2. Event `LOCK_RELEASED` dikirim **sebelum** `unlock()`.
3. Jangan menulis angka performa yang tidak ada di `docs/results/`.
4. Demo publik memutar **rekaman run JVM asli** untuk beban default. Beban lain memakai simulasi browser dan **selalu** berlabel begitu; angkanya tidak boleh dikutip sebagai hasil Java.
5. Migration yang sudah di-commit tidak diedit; tambah file baru.
6. Dokumen publik berbahasa Inggris; HANDOFF dan AGENTS berbahasa Indonesia.
7. Jangan push, deploy, atau membuat repo publik tanpa izin pemilik di chat.

## Verifikasi
```bash
cd backend && mvn test            # unit + API, tanpa database
cd backend && mvn verify          # + integration test PostgreSQL (Docker, atau LAB_DB_URL)
cd frontend && npm ci && npm test && npm run build
```
