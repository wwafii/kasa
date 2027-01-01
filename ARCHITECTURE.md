# Kasa — Architecture & Implementation Spec

**Auto-Expense & Cashflow Tracker** untuk Android Native — offline-first, privacy-first, deterministik.
Menangkap notifikasi m-banking / e-wallet Indonesia secara otomatis lewat `NotificationListenerService`, lalu mengekstrak dan mengklasifikasikannya tanpa AI, LLM, cloud, atau OCR.

> Status: **Tahap 1–7 selesai dan terverifikasi** (fondasi Room/Hilt + parser BCA & GoPay + core engine & policy + NotificationListenerService/1-tap triage + repository interfaces/Compose fondasi, Onboarding, Dashboard, Inbox, Transaksi, Akun, Hutang/Piutang, Settings, Backup/Export-Import JSON+CSV via SAF, Health Check OEM, WorkManager purge; semua test, build & lint hijau). Sisa: Tahap 8 (instrumented test + hardening + polish). Satu-satunya dokumen arsitektur: file ini.

---

## 1. Identitas & Tech Stack (Terkunci)

| Item | Keputusan |
|---|---|
| Nama | Kasa |
| Package | `dev.wafiul.kasa` |
| Platform | Pure Android Native (Kotlin), Min SDK 26 (Android 8.0), Target SDK terbaru |
| UI | Jetpack Compose + Material 3 |
| Database | Room (SQLite lokal, `exportSchema = true`) + Kotlin Coroutines & `Flow` |
| Preferences | Jetpack DataStore (tema, whitelist app, onboarding) |
| DI | **Hilt** (direkomendasikan vs Koin) |
| Background | `NotificationListenerService` + `BroadcastReceiver` + `WorkManager` (pembersihan `rawNotificationText` & health-check berkala) |
| Prinsip | **100% offline / lokal. Tanpa AI, LLM, cloud server, OCR.** |

### Design Language — Minimalis Enterprise (Linear / Stripe Dashboard)
- Flat surface, `1dp` hairline divider, minim drop shadow / elevation, whitespace lega.
- Warna netral dominan + semantic color terbatas:
  - merah = keluar, hijau = masuk, biru/netral = transfer, amber = pending.
- **Wajib** `fontFeatureSettings = "tnum"` (tabular numbers) untuk semua nominal Rupiah.

### Rekomendasi DI: Hilt > Koin
- Integrasi resmi dengan `ViewModel`, `WorkManager`, dan `EntryPoint` untuk `Service` / `BroadcastReceiver`.
- Compile-time graph & error checking (sinyal kualitas untuk portofolio Senior/Tech Lead).
- Koin lebih ringan, tapi butuh boilerplate manual untuk entry point di komponen Android.

---

## 2. Arsitektur Domain & Akuntansi

### 5 Tipe Transaksi (`TransactionType`)
| Tipe | Makna | Dampak |
|---|---|---|
| `EXPENSE` | Uang keluar & habis | Net worth turun |
| `INCOME` | Uang masuk & menambah kekayaan | Net worth naik |
| `TRANSFER` | Pindah saldo antar akun sendiri (`+ feeAmount` bila ada biaya admin) | Net worth tetap, kecuali fee |
| `DEBT` | Hutang (liability): masuk saat meminjam, keluar saat melunasi | Sesuai arah |
| `RECEIVABLE` | Piutang (asset): keluar saat meminjamkan, masuk saat dilunasi | Sesuai arah |

### Status (`TransactionStatus`)
- `PENDING` — rancu dari notifikasi, menunggu klasifikasi user.
- `CONFIRMED` — final, masuk laporan cashflow & saldo.
- `IGNORED` — ditandai user diabaikan (**tidak dihapus** agar tetap memblokir duplikasi saat notifikasi di-update).

### Aturan Integritas
- Nominal **wajib `Long`** (Rupiah bulat, tanpa `Double`/`Float`); `amount > 0`, `feeAmount >= 0`.
- Waktu disimpan sebagai `Long` epoch millis UTC; batas bulan dihitung dalam `Asia/Jakarta` (atau preferensi timezone user).
- **Saldo bukan sumber kebenaran**: dihitung dari `initial_balance + SUM(transaksi CONFIRMED)` (ledger, bukan saldo mutable → anti drift).
- **Leaf rule**: `isSplitParent=0` = satu-satunya baris yang dihitung di saldo, cashflow, dan daftar transaksi.
- **Satu notifikasi = satu baris**: biaya admin disimpan sebagai `feeAmount` di baris `TRANSFER` yang sama (bukan baris `EXPENSE` terpisah).
- **Transisi `PENDING → CONFIRMED` wajib valid**: `accountId != null` (dan untuk `TRANSFER`: `targetAccountId != null && targetAccountId != accountId`). Divalidasi di `domain/policy/TransactionValidator` pada semua jalur.

---

## 3. Struktur Package (`dev.wafiul.kasa`)

```text
dev.wafiul.kasa/
├── KasaApp.kt                      # @HiltAndroidApp
├── di/                             # Hilt modules (Db, DataStore, Parser, Repository)
├── domain/
│   ├── model/                      # enums + model murni Kotlin
│   ├── repository/                 # interface repository
│   └── policy/                     # pure business rules (TransactionValidator, split, settlement)
├── data/
│   ├── local/
│   │   ├── db/                     # KasaDatabase.kt, Converters.kt, Migrations/, schemas/
│   │   ├── entity/                 # Room @Entity
│   │   ├── dao/                    # @Dao + Flow queries
│   │   └── datastore/              # UserPrefs
│   ├── repository/                 # implementasi Room-backed
│   └── export/                     # JsonBackupExporter/Importer, CsvExporter (SAF)
├── parser/
│   ├── model/                      # NotificationPayload, ParseResult, ParseOutcome
│   ├── BankNotificationParser.kt
│   ├── ParserRegistry.kt           # packageName -> parser
│   └── bank/                       # BcaParser.kt, GopayParser.kt, ...
├── engine/
│   ├── DedupEngine.kt
│   ├── RuleEngine.kt
│   └── TransactionProcessor.kt     # Mutex: parse -> dedup -> rule -> persist -> notify
├── service/
│   ├── KasaNotificationListenerService.kt
│   ├── NotificationActionReceiver.kt
│   ├── TriageEntryPoint.kt
│   ├── TriageNotifier.kt
│   └── StatusBarNotificationMapper.kt
├── worker/                         # WorkManager: raw text purge, health check
├── ui/
│   ├── theme/ navigation/ components/
│   ├── dashboard/ transactions/ triage/ accounts/ debt/ settings/ onboarding/
│   └── triage/TriageBottomSheetActivity.kt   # transparent activity
└── util/                           # MoneyFormatter(tnum), DateTime, Hashing
```

Pragmatis MVP: tidak ada layer `usecase` per fitur; logika penting di `engine/` + `domain/policy/` agar mudah di-unit-test. UI MVVM (`ViewModel` + `Flow`).

---

## 4. Skema Room SQLite

### Enums & Entities

```kotlin
// domain/model/Enums.kt
enum class TransactionType { EXPENSE, INCOME, TRANSFER, DEBT, RECEIVABLE }
enum class TransactionStatus { PENDING, CONFIRMED, IGNORED }
enum class Direction { IN, OUT }
enum class AccountType { BANK, EWALLET, CASH }

// accounts
@Entity(tableName = "accounts", indices = [Index("sourcePackage", "isActive")])
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType,
    val sourcePackage: String? = null,   // mapping notifikasi -> akun
    val accountHint: String? = null,     // 4 digit terakhir utk disambiguasi multi-akun
    val initialBalance: Long = 0L,
    val currency: String = "IDR",
    val isActive: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long
)

// categories
@Entity(tableName = "categories", indices = [Index("type", "isActive")])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: TransactionType,
    val iconKey: String,
    val colorToken: String,              // semantic token
    val isSystem: Boolean = false,
    val isActive: Boolean = true
)

// transactions
@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(AccountEntity::class, parentColumns = ["id"], childColumns = ["targetAccountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(RuleEntity::class, parentColumns = ["id"], childColumns = ["ruleId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(TransactionEntity::class, parentColumns = ["id"], childColumns = ["parentTransactionId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(TransactionEntity::class, parentColumns = ["id"], childColumns = ["linkedTransactionId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [
        Index("status", "occurredAt"),
        Index("accountId", "occurredAt"),
        Index("targetAccountId"),
        Index("categoryId"),
        Index("ruleId"),
        Index("type", "status", "isSettled"),
        Index("dedupHash", "createdAt"),                              // A1: cocok dg query countDedup
        Index(value = ["sourceNotificationKey"], unique = true),      // A2: NULL tidak bentrok di SQLite
        Index("parentTransactionId"),
        Index("linkedTransactionId"),
        Index("sourcePackage", "occurredAt")
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TransactionType,
    val status: TransactionStatus,
    val direction: Direction,
    val amount: Long,                    // Rp bulat, > 0
    val feeAmount: Long = 0L,            // B4: biaya admin TRANSFER, ikut expense & saldo asal
    val occurredAt: Long,                // epoch millis UTC
    val createdAt: Long,                 // anchor dedup window (waktu proses lokal)
    val updatedAt: Long,
    val accountId: Long? = null,         // wajib non-null sebelum CONFIRMED (A5)
    val targetAccountId: Long? = null,   // TRANSFER
    val categoryId: Long? = null,
    val counterparty: String? = null,
    val note: String? = null,
    val rawNotificationText: String? = null,
    val sourcePackage: String? = null,
    val sourceNotificationKey: String? = null,
    val dedupHash: String? = null,
    val parserKey: String? = null,
    val parentTransactionId: Long? = null, // split child -> parent
    val isSplitParent: Boolean = false,    // parent container, dikecualikan dari laporan
    val linkedTransactionId: Long? = null, // pelunasan -> record DEBT/RECEIVABLE asli
    val isSettled: Boolean = false,        // cache, di-update atomik saat pelunasan
    val ruleId: Long? = null
)

// rules
// Catatan: markAsSettlementOf sengaja TANPA ForeignKey untuk menghindari circular FK
// (transactions.ruleId <-> rules.markAsSettlementOf); konsistensinya dijaga di Repository (@Transaction).
@Entity(
    tableName = "rules",
    indices = [
        Index("isEnabled", "priority"),
        Index("assignCategoryId"),
        Index("assignAccountId"),
        Index("assignTargetAccountId"),
        Index("markAsSettlementOf"),
    ],
    foreignKeys = [
        ForeignKey(CategoryEntity::class, parentColumns = ["id"], childColumns = ["assignCategoryId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(AccountEntity::class, parentColumns = ["id"], childColumns = ["assignAccountId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(AccountEntity::class, parentColumns = ["id"], childColumns = ["assignTargetAccountId"], onDelete = ForeignKey.SET_NULL),
    ]
)
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isEnabled: Boolean = true,
    val priority: Int = 0,
    val matchSourcePackage: String? = null,
    val matchDirection: Direction? = null,
    val matchCounterpartyContains: String? = null, // normalized lowercase
    val matchAmountExact: Long? = null,
    val assignType: TransactionType,
    val assignCategoryId: Long? = null,
    val assignAccountId: Long? = null,
    val assignTargetAccountId: Long? = null,
    val assignStatus: TransactionStatus = TransactionStatus.CONFIRMED,
    val markAsSettlementOf: Long? = null,
    val createdAt: Long,
    val updatedAt: Long
)

// unparsed_logs
@Entity(tableName = "unparsed_logs", indices = [Index("sourcePackage", "postedAt")])
data class UnparsedLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourcePackage: String,
    val sourceNotificationKey: String? = null,
    val postedAt: Long,
    val rawText: String?,                    // di-null-kan oleh UnparsedLogDao.purgeRawTextBefore (retensi C2)
    val reason: String,
    val payloadHash: String? = null,
    val isResolved: Boolean = false
)
```

### TypeConverter
```kotlin
class Converters {
    @TypeConverter fun fromTxType(v: TransactionType?) = v?.name
    @TypeConverter fun toTxType(v: String?) = v?.let(TransactionType::valueOf)
    @TypeConverter fun fromStatus(v: TransactionStatus?) = v?.name
    @TypeConverter fun toStatus(v: String?) = v?.let(TransactionStatus::valueOf)
    @TypeConverter fun fromDirection(v: Direction?) = v?.name
    @TypeConverter fun toDirection(v: String?) = v?.let(Direction::valueOf)
    @TypeConverter fun fromAccountType(v: AccountType?) = v?.name
    @TypeConverter fun toAccountType(v: String?) = v?.let(AccountType::valueOf)
}
```

### Database (`exportSchema = true` — A6)
```kotlin
@Database(
    entities = [AccountEntity::class, CategoryEntity::class, TransactionEntity::class,
                RuleEntity::class, UnparsedLogEntity::class],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class KasaDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun ruleDao(): RuleDao
    abstract fun unparsedLogDao(): UnparsedLogDao
}
```
Commit folder `schemas/` ke Git; **dilarang** `fallbackToDestructiveMigration()` di release; uji tiap migrasi dengan `MigrationTestHelper`.

### DAO Inti (contoh query `Flow`)
```kotlin
@Dao
interface TransactionDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) // A2: -1L == duplikat
    suspend fun insert(entity: TransactionEntity): Long

    @Update suspend fun update(entity: TransactionEntity)

    @Query("SELECT * FROM transactions WHERE status = 'PENDING' ORDER BY occurredAt DESC")
    fun observePending(): Flow<List<TransactionEntity>>

    @Query("""SELECT * FROM transactions
        WHERE isSplitParent=0
          AND (:type IS NULL OR type = :type)
          AND (:status IS NULL OR status = :status)
          AND (:accountId IS NULL OR accountId = :accountId OR targetAccountId = :accountId)
          AND (:q IS NULL OR counterparty LIKE '%' || :q || '%' OR note LIKE '%' || :q || '%')
          AND occurredAt BETWEEN :from AND :to
        ORDER BY occurredAt DESC""")
    fun observeFiltered(type: TransactionType?, status: TransactionStatus?, accountId: Long?,
                        q: String?, from: Long, to: Long): Flow<List<TransactionEntity>>

    @Query("""SELECT COUNT(*) FROM transactions
        WHERE dedupHash = :hash AND createdAt BETWEEN :from AND :to""")
    suspend fun countDedup(hash: String, from: Long, to: Long): Int

    @Query("SELECT EXISTS(SELECT 1 FROM transactions WHERE sourceNotificationKey = :key)")
    suspend fun existsByNotificationKey(key: String): Boolean

    // B5: feeAmount TRANSFER ikut expense (biaya admin = uang keluar yang benar-benar habis)
    @Query("""SELECT
        COALESCE(SUM(CASE WHEN type='INCOME' THEN amount ELSE 0 END),0) AS income,
        COALESCE(SUM(CASE
            WHEN type='EXPENSE' THEN amount
            WHEN type='TRANSFER' THEN feeAmount
            ELSE 0 END),0) AS expense
        FROM transactions
        WHERE status='CONFIRMED' AND isSplitParent=0
          AND occurredAt BETWEEN :from AND :to""")
    fun observeMonthlyCashflow(from: Long, to: Long): Flow<CashflowSummary>

    // B4: sisi keluar TRANSFER memotong amount + feeAmount; penerima tetap amount
    @Query("""SELECT
        COALESCE(SUM(CASE
            WHEN type='INCOME' THEN amount
            WHEN type='DEBT' AND direction='IN' THEN amount
            WHEN type='RECEIVABLE' AND direction='IN' THEN amount
            WHEN type='TRANSFER' AND targetAccountId=:accountId THEN amount
            ELSE 0 END),0) -
        COALESCE(SUM(CASE
            WHEN type='EXPENSE' THEN amount
            WHEN type='DEBT' AND direction='OUT' THEN amount
            WHEN type='RECEIVABLE' AND direction='OUT' THEN amount
            WHEN type='TRANSFER' AND accountId=:accountId THEN amount + feeAmount
            ELSE 0 END),0)
        FROM transactions
        WHERE status='CONFIRMED' AND isSplitParent=0
          AND (accountId=:accountId OR targetAccountId=:accountId)""")
    fun observeAccountBalanceDelta(accountId: Long): Flow<Long>

    @Query("""SELECT COALESCE(SUM(amount - (
            SELECT COALESCE(SUM(s.amount),0) FROM transactions s
            WHERE s.linkedTransactionId = t.id AND s.status='CONFIRMED'
              AND s.isSplitParent=0 AND s.type = t.type)),0)
        FROM transactions t
        WHERE t.type=:type AND t.status='CONFIRMED' AND t.isSettled=0
          AND t.linkedTransactionId IS NULL""")
    fun observeOutstanding(type: TransactionType): Flow<Long>

    @Query("""SELECT * FROM transactions
        WHERE type=:type AND status='CONFIRMED' AND isSettled=0
          AND linkedTransactionId IS NULL
          AND (:counterparty IS NULL OR counterparty = :counterparty)
          AND (:amount IS NULL OR amount = :amount)
        ORDER BY occurredAt DESC""")
    suspend fun findOpenDebtOrReceivable(type: TransactionType, counterparty: String?, amount: Long?): List<TransactionEntity>
}

data class CashflowSummary(val income: Long, val expense: Long)
```

Operasi split & settlement wajib dibungkus `@Transaction` (atomik).

---

## 5. Arsitektur Parser Deterministik

```kotlin
data class NotificationPayload(
    val sourcePackage: String,
    val notificationKey: String?,
    val postedAt: Long,
    val title: String? = null,
    val text: String? = null,
    val bigText: String? = null,
    val subText: String? = null
) {
    // Computed get(): selalu sinkron walau payload.copy() dipanggil; bigText menggantikan preview text
    val content: String get() = /* bigText (atau text) digabung title & subText tanpa duplikasi */ ...
}

data class ParseResult(
    val amount: Long,
    val direction: Direction,
    val counterparty: String? = null,
    val accountHint: String? = null,
    val occurredAt: Long? = null,          // dibiarkan null; processor memakai payload.postedAt (epoch exact)
    val feeAmount: Long = 0L,              // B4: biaya admin, 0 jika tidak ada
    val parserKey: String,
    val rawText: String
) {
    init { require(amount > 0L); require(feeAmount >= 0L) }
}

sealed interface ParseOutcome {
    data class Success(val data: ParseResult) : ParseOutcome
    data class NotTransaction(val reason: String) : ParseOutcome
    data class Failed(val reason: String, val rawText: String) : ParseOutcome
}

interface BankNotificationParser {
    val packageName: String
    val parserKey: String
    val supportedPackages: Set<String> get() = setOf(packageName) // default = primary package (multi-app friendly)
    fun parse(payload: NotificationPayload): ParseOutcome
}

class ParserRegistry(parsers: Set<@JvmSuppressWildcards BankNotificationParser>) {
    val supportedPackages: Set<String>
    fun find(packageName: String): BankNotificationParser?
}
```

### Implementasi BCA & GoPay (Multi-Package & Hilt Multibinding)
`BcaParser` dan `GopayParser` mendelegasikan parsing ke `parser/internal/DeterministicBankParser` dengan profil deklaratif `ParserProfile` masing-masing sehingga logika ekstraksi bersama tidak terduplikasi, sementara aturan spesifik tiap bank tetap terisolasi. DI memakai Hilt `@Binds @IntoSet` di `di/ParserModule.kt` (Strategy Pattern compile-safe).

Package Play Store (sudah diverifikasi) yang didukung:
| Parser | `packageName` (primary) | `supportedPackages` | Arah `topUpDirection` |
|---|---|---|---|
| `BcaParser` | `com.bca` | `com.bca` (BCA mobile), `com.bca.mybca.omni.android` (myBCA) | `OUT` (top up wallet memotong saldo bank) |
| `GopayParser` | `com.gojek.gopay` | `com.gojek.gopay` (GoPay standalone), `com.gojek.app` (Gojek) | `IN` (top up menambah saldo GoPay) |

Aturan deterministik inti:
- **Nominal `Long` wajib berprefix `Rp`/`IDR`** — mencegah nomor rekening/kode OTP terbaca sebagai nominal. Format didukung: `25.000`, `25.000,50` (sen dibuang), `Rp.25.000`, serta `25,000` (format ribuan locale Inggris). Jika tanpa prefix mata uang → `Failed("amount_not_found")`.
- **Pemisahan `feeAmount` & saldo**: nominal berlabel `biaya admin/transaksi/layanan/transfer` masuk `feeAmount` (dikecualikan dari kandidat nominal utama), dan angka yang langsung didahului label `saldo/sisa saldo/saldo akhir` diabaikan.
- **Arah IN/OUT berbasis posisi frasa spesifik dulu, lalu keyword umum**: `transfer ke` / `kirim uang` / `pembayaran` / `pembelian` / `saldo terpotong` / `tarik tunai` → `OUT`; `transfer dari` / `dana masuk` / `menerima uang` / `saldo bertambah` / `setor tunai` / `refund` → `IN`. Keyword `kredit` yang didahului `kartu ` tidak dihitung sebagai mutasi kredit (bayar kartu kredit = `OUT`).
- **`NotTransaction` (berhenti tanpa `unparsed_logs`)**: konten kosong, OTP/kode akses/PIN, aktivitas keamanan akun (login/perangkat baru/aktivasi), pengingat tagihan belum dibayar, promo tanpa indikator transaksi berhasil, info cek saldo (BCA), GoPay Coins (loyalty, bukan Rupiah), pembayaran tunai ke driver (Gojek), dan notifikasi non-keuangan seperti tracking kurir (`not_a_financial_transaction`).
- **`Failed` (lanjut ke `unparsed_logs`)**: teks terindikasi transaksi finansial namun nominal (`amount_not_found`) atau arah (`direction_not_found`) tidak dapat diekstrak.
- `ParserRegistry` mengindeks semua `supportedPackages` dan **melempar `IllegalArgumentException` saat inisialisasi bila ada dua parser mengklaim package yang sama** (fail-fast).
- Tambahkan fixture baru cukup dengan menaruh file `.properties` baru di `src/test/resources/fixtures/<bank>/` — `FixtureRunner` otomatis menjalankan seluruh file di folder tersebut dan gagal bila jumlah fixture turun di bawah batas minimum.

### Strategi Pengujian Parser
- Parser & RuleEngine = **murni Kotlin** (tanpa Android framework) → JUnit4 cepat, nol dependency JSON tambahan.
- Fixture di `src/test/resources/fixtures/<bank>/*.properties` (UTF-8, dimuat lewat `InputStreamReader(UTF_8)`): key `package` (opsional), `title`, `text`, `bigText`, `subText`, `outcome` (`SUCCESS`/`NOT_TRANSACTION`/`FAILED`), `amount`, `direction`, `counterparty`, `accountHint`, `feeAmount`, `reason`.
- Setiap bank punya test: valid debit, valid kredit, biaya admin, arah ambigu `ke ... dari ...`, top-up arah beda bank vs wallet, kartu kredit, sen/format Inggris, OTP/promo/login/Coins/tunai (NotTransaction), format baru tanpa `Rp` / tanpa arah (`Failed` → `unparsed_logs`), serta unit test `NotificationPayload`, `ParseResult` invariant, dan `ParserRegistry`.

---

## 6. Alur Data End-to-End

```text
[App m-banking / e-wallet] -> Android Notification
  │
  ▼
KasaNotificationListenerService
  - onListenerConnected(): 1x sweep activeNotifications (B2, lewati package Kasa)
  - onNotificationPosted(sbn): filter whitelist (DataStore), bukan self, bukan group summary
  - ekstrak NotificationPayload (key, postedAt, title, text, bigText)
  - delegasi ke TransactionProcessor.process(payload)  [Mutex, B1]
  │
  ▼
TransactionProcessor (engine, serial via Mutex)
  1. ParserRegistry.find(package) -> parse()
        - NotTransaction -> stop
        - Failed -> dedup sourceNotificationKey di unparsed_logs, lalu insert unparsed_logs(reason, rawText, payloadHash) -> stop
  2. DedupEngine (DEDUP_WINDOW_MS = 10_000L)
       - Lapisan 1: existsByNotificationKey -> stop (exact, unbounded)
       - Lapisan 2: countDedup(hash, now-10s .. now) > 0 -> stop
       - hash = sha256(pkg|direction|amount|counterpartyNorm|accountHint)
       - anchor = createdAt (waktu proses lokal), bukan occurredAt
       - final guard: @Insert(IGNORE) -> -1L == duplikat (A2)
  3. Resolusi akun (B3): isActive=1, >1 cocok -> accountHint; tetap ambigu -> PENDING
  4. RuleEngine (aturan aktif by priority)
       - match & accountId unambiguous -> CONFIRMED (type/category/account/linked settlement)
       - no match / ambigu -> PENDING (default OUT->EXPENSE, IN->INCOME)
  5. TransactionValidator (A5): wajib accountId!=null sblm CONFIRMED
   6. Room @Transaction (`TransactionDao.insertAutoTransaction`): validasi settlement via `SettlementCalculator` + `TransactionValidator`, insert tx (amount + feeAmount); jika ditolak (`-2L`) → fallback `PENDING`; jika sukses & settlement → `refreshSettlementState` atomik; `-1L` = duplikat unique index
  7. Jika PENDING -> post notifikasi lokal (C1) dengan 3 action + Smart Swap 2-arah:
       - OUT: [Pengeluaran] [Pindah Saldo] [Piutang] / [Bayar Hutang*]
       - IN : [Pemasukan]  [Pindah Saldo] [Hutang]   / [Lunasin Piutang*]
       (*OUT: findOpenDebtOrReceivable(DEBT, ...); IN: ... (RECEIVABLE, ...)
         -- keduanya deterministik via counterparty/amount, setGroup("kasa_triage"))
  │
   ├──> [Tap action] NotificationActionReceiver (goAsync + Hilt EntryPoint)
   │       - TriageActionPolicy + TransactionValidator -> confirmPending atomik (+ RuleEntity opsional), cancel notifikasi
   │       - Smart Swap 2-arah: slot ke-3 [Piutang/Hutang] ↔ [Bayar Hutang/Lunasin Piutang] via selectSmartSwap
   │       - UserPrefs DataStore: override whitelist package (default = ParserRegistry.supportedPackages)
   │
   ├──> [Tap body] TriageBottomSheetActivity (transparent Compose, Tahap 6; content intent ditunda)
  │       - pilih kategori/akun/tautan pelunasan/centang "Simpan sbg aturan otomatis"
  │
  ├──> [WorkManager] purge rawNotificationText berkala (C2) + health-check (B2)
  └──> [Compose UI] <-- Flow dari Room DAO
          - Dashboard, Inbox "Perlu Dirapikan", Hutang/Piutang, Laporan bulanan
          - batas bulan via ZoneId.systemDefault() / Asia/Jakarta (B5)
          - semua nominal: formatter Rp + fontFeatureSettings = "tnum"
```

---

## 7. Daftar Fitur (Scope)

### A. Core Automation Engine
- Capture whitelist: BCA mobile, myBCA, Bank Jago, Livin' by Mandiri, BRImo, SeaBank, GoPay, DANA, ShopeePay, OVO.
- Strategy Pattern parser per bank/e-wallet (deterministik, regex).
- Deduplication 2-lapis: `sourceNotificationKey` (tak terbatas waktu) + `dedupHash` window 10 detik + unique index.
- Auto-Rule Engine → `CONFIRMED` otomatis tanpa gangguan user (selama akun unambiguous).
- `unparsed_logs` untuk audit & penambahan pola baru.

### B. 1-Tap HITL Triage
- Maksimal 3 tombol aksi notifikasi + Smart Swap 2-arah deterministik.
- `TriageBottomSheetActivity` transparan (tanpa buka aplikasi penuh).
- In-App Triage Inbox: tab `"Perlu Dirapikan"` berisi semua `PENDING`.

### C. Manajemen Keuangan & Akuntansi
- Multi-akun/wallet dengan saldo berjalan terhitung dari `CONFIRMED`.
- Kategori bawaan + custom (ikon & warna semantik).
- Debt & Receivable Tracker: daftar terpisah, pelunasan penuh/bertahap (`is_settled`, `linked_transaction_id`), ringkasan belum lunas.
- Manual input & edit (cash + hasil auto-capture).
- Manual Split Transaction: `parent_transaction_id`, validasi atomik `sum(children.amount) == parent.amount`, parent tidak dihitung ganda.

### D. Analitik, Pencarian & Laporan
- Dashboard: Net Cashflow, Pemasukan vs Pengeluaran bulan ini (termasuk `feeAmount` TRANSFER), badge `PENDING`.
- Filter & search: merchant/catatan, rentang tanggal, akun, kategori, tipe, status.
- Ringkasan bulanan: bar proporsional minimalis per kategori (bukan pie chart).

### E. Privacy, Utility & Data Portability
- App Whitelist Manager.
- Auto-Rule Manager (enable/disable/edit/hapus).
- Local Backup & Export 100% offline: JSON (SAF) import/export + CSV export.
- Onboarding & Permission Wizard: Notification Access + `POST_NOTIFICATIONS` (API 33+) + matikan Battery Optimization (Xiaomi/Oppo/Vivo/Samsung) + Health Check.
- WorkManager: pembersihan berkala `rawNotificationText` + health-check izin/baterai.

---

## 8. Best Practice & Keputusan Desain
1. **Hilt** untuk DI compile-time & entry point Android.
2. **Ledger, bukan saldo mutable** → saldo derivable, anti drift.
3. **`Long` Rp bulat** selalu; `Double`/`Float` dilarang untuk nominal.
4. **Dedup 2-lapis**: `sourceNotificationKey` (unique index, unbounded) + `dedupHash` window **10 detik** (satu arah: `now-10s..now`, di-anchor ke `createdAt`); `IGNORED` **tetap ikut memblokir duplikasi**. Trade-off: repost identik key baru setelah >10 detik (langka) ditangani manual.
5. **Split anti double-count**: parent = container (`isSplitParent=1`), semua query laporan/saldo/daftar memakai `isSplitParent=0`.
6. **Settlement**: baris pelunasan wajib `type` sama dgn record asli, arah berlawanan (`DEBT`→`OUT`, `RECEIVABLE`→`IN`), `linkedTransactionId = idAsli`, `status='CONFIRMED'`, `sum(pelunasan) <= amountAsli`; `isSettled` di-refresh atomik.
7. **Biaya admin (B4)**: `feeAmount` di baris `TRANSFER` (1 notifikasi = 1 baris), masuk `expense` bulanan & sisi keluar saldo asal.
8. **Notification action cepat**: `goAsync()` + coroutine; `FLAG_IMMUTABLE`, `requestCode` unik, `setGroup`.
9. **Fail-safe parser**: gagal parse != crash, tulis `unparsed_logs`; simpan `rawText` untuk audit lalu dibersihkan berkala.
10. **Privasi**: tanpa `INTERNET`, `allowBackup="false"`, SAF untuk export/import, `@Keep` model JSON/enum, tanpa log raw notifikasi di release.
11. **Keandalan OEM**: `Mutex` + unique index, sweep `activeNotifications` saat rebind, pandu battery optimization + autostart, Health Check jujur soal batasan platform.
12. **Migrasi aman**: `exportSchema = true`, `schemas/` di-commit, `MigrationTestHelper`, tanpa `fallbackToDestructiveMigration()` di release.
13. **Testability**: parser, dedup, rule engine, `TransactionValidator`, validator split/settlement = pure Kotlin, JUnit + fixture nyata.

---

## 9. Roadmap (Tahapan)
- [x] Tahap 0: Diskusi fondasi arsitektur + review 14 item
- [x] Tahap 1: Setup Gradle, Hilt, Room + entities/DAO + TypeConverter + `exportSchema = true` (terverifikasi: `./gradlew assembleDebug` & `./gradlew test` hijau, `1.json` ter-generate)
- [x] Tahap 2: ParserRegistry (multi-package + Hilt multibinding) + BcaParser & GopayParser + 26 JUnit fixtures (terverifikasi `./gradlew test` & `assembleDebug` hijau)
- [x] Tahap 3: `DedupEngine`, `RuleEngine`, `TransactionProcessor`, `EngineStore`/`RoomEngineStore`, `domain/policy` (`TransactionValidator`, `SplitValidator`, `SettlementCalculator`), `util/Hashing`, `di/EngineModule`, query DAO pendukung + 61 unit test & instrumented DAO test (terverifikasi `./gradlew test assembleDebug` & `compileDebugAndroidTestKotlin` hijau; `1.json` tidak berubah)
- [x] Tahap 4: `UserPrefs` DataStore, `NotificationMonitorPolicy`, `KasaNotificationListenerService` (B1/B2), `StatusBarNotificationMapper`, `TriageNotifier` (C1), `NotificationActionReceiver` + Hilt `TriageEntryPoint`, `TriageActionPolicy`/`TriageRepository`/`RoomTriageStore`, `TransactionDao.confirmPending` atomik + 28 unit test & instrumented DAO test (terverifikasi `./gradlew test assembleDebug compileDebugAndroidTestKotlin lint` hijau, 110 unit test/variant; `1.json` tidak berubah)
- [x] Tahap 5a: `domain/repository` + `RepositoryModule` + seed `CategoryDefaults`, `DateTimeUtil` (B5), `KasaTheme` + `AmountText(tnum)`, `MainActivity`/`KasaNavHost`, `Onboarding`, `Dashboard`, `Inbox`
- [x] Tahap 5b: `KasaAppScaffold` (single Scaffold + NavigationBar), layar `Transaksi` (filter tipe/akun/bulan, pencarian, input manual tervalidasi) & `Akun` (saldo dihitung, tambah/ubah akun)
- [x] Tahap 5c: layar `Hutang/Piutang` (daftar belum lunas + catat pelunasan via `SettlementCalculator`) & `Settings` (whitelist paket, retensi raw text, status izin)
- [x] Tahap 6: `TriageBottomSheetActivity`, Split
- [x] Tahap 7: Export/Import JSON & CSV via SAF, Health Check OEM, WorkManager purge
- [ ] Tahap 8: Instrumented test + hardening + polish tnum/semantic colors

### Estimasi
MVP realistis ~4–8 minggu untuk 1 developer. Risiko utama: variasi format notifikasi bank, duplikasi, dan OEM yang mematikan listener — **bukan UI**.

---

## 10. Verifikasi (saat implementasi)
- `./gradlew test` (JUnit: parser, dedup, rule, `TransactionValidator`, split validator, settlement calc, DAO query & migrasi)
- `./gradlew lint` / `./gradlew ktlintCheck` (jika ditambahkan)
- `./gradlew assembleDebug` + uji manual di perangkat dengan notifikasi asli (anonim)
- Catatan environment: Gradle 8.9 (wrapper `./gradlew`) dan Android SDK (`platforms;android-35`, `build-tools;35.0.0`, `platform-tools`) terpasang di `~/tools/` (`sdk.dir` di `local.properties`, `ANDROID_HOME` di shell rc).
- Sudah diverifikasi: `./gradlew test assembleDebug compileDebugAndroidTestKotlin lint -Dorg.gradle.jvmargs=-Xmx2g --no-daemon` (sukses; 127 unit test per variant, 0 gagal, 0 error lint; `app-debug.apk` terbentuk), dan `app/schemas/dev.wafiul.kasa.data.local.db.KasaDatabase/1.json` tidak berubah sejak Tahap 1. `KasaDatabaseTest`, `TransactionEngineDaoTest`, & `RoomTransactionRepositoryTest` adalah instrumented test → jalankan via `./gradlew connectedAndroidTest` dengan emulator/perangkat.

---

## 11. Checklist Wajib Implementasi (14 Item — Hasil Review Tahap 0)

### A. Database & Skema Room SQLite

- [x] **A1. Index `dedupHash` salah kolom** — Query `countDedup` memfilter `dedupHash + createdAt`, tapi index-nya `Index("dedupHash", "occurredAt")`. **Fix:** `Index("dedupHash", "createdAt")` → sudah diterapkan di §4.
- [x] **A2. Unique Index pada `sourceNotificationKey`** — Dua notifikasi identik di milidetik sama bisa lolos cek sebelum INSERT (TOCTOU). **Fix:** `Index(value = ["sourceNotificationKey"], unique = true)`; beberapa `NULL` tidak bentrok di SQLite; `@Insert(OnConflictStrategy.IGNORE)` mengembalikan `-1L` = duplikat → sudah diterapkan di §4.
- [x] **A3. Self-referencing FK pada `parentTransactionId` & `linkedTransactionId`** — Risiko orphan record. **Fix:** FK eksplisit ke `TransactionEntity` dengan `onDelete = RESTRICT` + aturan Repository (jangan hard-delete parent yang masih punya child/pelunasan) → sudah diterapkan di §4.
- [x] **A4. Celah FK di `RuleEntity`** — `assignCategoryId`, `assignAccountId`, `assignTargetAccountId` memakai `ForeignKey ... onDelete = SET_NULL` + `Index` masing-masing. Pengecualian disengaja: `markAsSettlementOf` **tanpa FK** (hanya `Index`) untuk memutus circular FK `transactions.ruleId ↔ rules.markAsSettlementOf`; konsistensinya dijaga di Repository — sudah diterapkan di §4.
- [x] **A5. Validasi `accountId` saat `PENDING → CONFIRMED`** — Tanpa `accountId`, nominal hilang dari saldo. **Fix:** wajib `accountId != null` (+ `targetAccountId != null && != accountId` untuk `TRANSFER`) di `TransactionValidator`, dipanggil di semua jalur transisi (`insertAutoTransaction` & `confirmPending`).
- [ ] **A6. Skema Migrasi Room (`exportSchema`)** — **Fix:** `exportSchema = true`, commit `schemas/`, dilarang `fallbackToDestructiveMigration()` di release, uji dengan `MigrationTestHelper`.

### B. Concurrency, Parsing & Logika Akuntansi

- [x] **B1. Race Condition di `NotificationListenerService`** — `onNotificationPosted()` bisa paralel. **Fix:** `Mutex` di `TransactionProcessor`, scope `SupervisorJob() + Dispatchers.IO` di-cancel di `onDestroy()`. `Mutex` + unique index A2 = jaminan penuh (D3).
- [x] **B2. Notifikasi Terlewat Saat Service Di-rebind OS** — **Fix:** sweep 1x `activeNotifications` di `onListenerConnected()` (lepati package Kasa sendiri). Batasan platform: hanya notifikasi yang masih tampil yang bisa dipulihkan (D4).
- [x] **B3. Multi-Akun dengan `sourcePackage` Sama** — **Fix:** filter `isActive = 1`, disambiguasi `accountHint` (4 digit terakhir); jika tetap ambigu → `accountId = null` saat `PENDING` dan **jangan** auto-`CONFIRMED` (D2).
- [x] **B4. Biaya Admin pada `TRANSFER` (DISEPAKATI, D1)** — **Fix:** `feeAmount: Long = 0L` di `ParseResult` & `TransactionEntity`; 1 notifikasi = 1 baris; `observeAccountBalanceDelta` memakai `amount + feeAmount` di sisi keluar; `observeMonthlyCashflow` menjumlahkan `feeAmount` ke `expense` (`SUM(CASE WHEN type='EXPENSE' THEN amount WHEN type='TRANSFER' THEN feeAmount ELSE 0 END)`).
- [x] **B5. Timezone Batas Bulan** — **Fix:** `DateTimeUtil.monthRange` menghitung `from`/`to` dengan `Asia/Jakarta` sebelum `toEpochMilli()`; diuji di `DateTimeUtilTest`.

### C. Notifikasi Android, Privasi & Release Build

- [x] **C1. PendingIntent, `requestCode` & Notification Grouping** — **Fix:** `FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT`, `requestCode` unik per `(txId, actionOrdinal)`, `setGroup("kasa_triage")` + group summary.
- [ ] **C2. Retensi `rawNotificationText`** — **Fix:** tanpa logging di release + auto-purge berkala / toggle Settings; berlaku juga untuk `unparsed_logs.rawText`.
- [ ] **C3. Cloud Auto Backup & ProGuard/R8** — **Fix:** `android:allowBackup="false"` + `fullBackupContent="false"` / `dataExtractionRules` (API 31+); `@Keep` + rules R8 untuk model JSON & enum.

### D. Catatan Review (Keputusan Turunan)
- **D1 (B4):** pendekatan baris `EXPENSE` terpisah dibatalkan karena bertabrakan dengan unique index A2 (`sourceNotificationKey` tidak bisa dipakai dua baris). `feeAmount` di baris `TRANSFER` lebih atomik dan dedup-friendly; biaya admin tetap dihitung sebagai `expense` bulanan.
- **D2 (A5 ↔ B3):** ambiguitas akun memaksa `PENDING`, bukan auto-`CONFIRMED`.
- **D3 (A2 ↔ B1):** `Mutex` = serialisasi in-process; unique index = jaminan integritas SQLite.
- **D4 (B2):** `activeNotifications` hanya memulihkan notifikasi yang masih tampil; sampaikan jujur di UI/Health Check.
- **D5 (WorkManager):** peran sah = purge `rawNotificationText` berkala (C2) + health-check (B2); backup tetap eksplisit via SAF (C3).
