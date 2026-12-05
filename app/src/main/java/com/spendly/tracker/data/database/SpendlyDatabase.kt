package com.spendly.tracker.data.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteColumn
import androidx.room.DeleteTable
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.spendly.tracker.data.database.converter.Converters
import com.spendly.tracker.data.database.dao.AccountBalanceDao
import com.spendly.tracker.data.database.dao.ProfileDao
import com.spendly.tracker.data.database.dao.BankNotificationDao
import com.spendly.tracker.data.database.dao.BudgetDao
import com.spendly.tracker.data.database.dao.CardDao
import com.spendly.tracker.data.database.dao.CategoryDao
import com.spendly.tracker.data.database.dao.ChatDao
import com.spendly.tracker.data.database.dao.ExchangeRateDao
import com.spendly.tracker.data.database.dao.LoanDao
import com.spendly.tracker.data.database.dao.MerchantAliasDao
import com.spendly.tracker.data.database.dao.MerchantMappingDao
import com.spendly.tracker.data.database.dao.BudgetSnapshotDao
import com.spendly.tracker.data.database.dao.TransactionGroupDao
import com.spendly.tracker.data.database.dao.RuleApplicationDao
import com.spendly.tracker.data.database.dao.RuleDao
import com.spendly.tracker.data.database.dao.SubscriptionDao
import com.spendly.tracker.data.database.dao.SubscriptionSuggestionDao
import com.spendly.tracker.data.database.dao.SalaryMonthOverrideDao
import com.spendly.tracker.data.database.dao.TransactionDao
import com.spendly.tracker.data.database.dao.TransactionReceiptDao
import com.spendly.tracker.data.database.dao.TransactionSplitDao
import com.spendly.tracker.data.database.dao.UnrecognizedSmsDao
import com.spendly.tracker.data.database.dao.GoalContributionDao
import com.spendly.tracker.data.database.dao.GoalDao
import com.spendly.tracker.data.database.dao.InsightsCacheDao
import com.spendly.tracker.data.database.entity.AccountBalanceEntity
import com.spendly.tracker.data.database.entity.GoalContributionEntity
import com.spendly.tracker.data.database.entity.GoalEntity
import com.spendly.tracker.data.database.entity.ProfileEntity
import com.spendly.tracker.data.database.entity.BankNotificationEntity
import com.spendly.tracker.data.database.entity.BudgetCategoryEntity
import com.spendly.tracker.data.database.entity.BudgetCategoryMonthSnapshotEntity
import com.spendly.tracker.data.database.entity.BudgetEntity
import com.spendly.tracker.data.database.entity.BudgetMonthSnapshotEntity
import com.spendly.tracker.data.database.entity.CardEntity
import com.spendly.tracker.data.database.entity.CategoryEntity
import com.spendly.tracker.data.database.entity.ChatMessage
import com.spendly.tracker.data.database.entity.ExchangeRateEntity
import com.spendly.tracker.data.database.entity.LoanEntity
import com.spendly.tracker.data.database.entity.MerchantAliasEntity
import com.spendly.tracker.data.database.entity.MerchantMappingEntity
import com.spendly.tracker.data.database.entity.TransactionGroupEntity
import com.spendly.tracker.data.database.entity.RuleApplicationEntity
import com.spendly.tracker.data.database.entity.RuleEntity
import com.spendly.tracker.data.database.entity.SubscriptionEntity
import com.spendly.tracker.data.database.entity.SubscriptionSuggestionEntity
import com.spendly.tracker.data.database.entity.SalaryMonthOverrideEntity
import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionReceiptEntity
import com.spendly.tracker.data.database.entity.TransactionSplitEntity
import com.spendly.tracker.data.database.entity.UnrecognizedSmsEntity
import com.spendly.tracker.data.database.entity.InsightsCacheEntity
import com.spendly.tracker.data.database.entity.PrepaidAllocationEntity
import com.spendly.tracker.data.database.entity.PrepaidExpenseEntity
import com.spendly.tracker.data.database.dao.PrepaidAllocationDao
import com.spendly.tracker.data.database.dao.PrepaidExpenseDao
import com.spendly.tracker.data.database.dao.PlannedPurchaseDao
import com.spendly.tracker.data.database.entity.PlannedPurchaseEntity
import com.spendly.tracker.data.database.entity.PurchaseFundingEntity
import com.spendly.tracker.data.database.entity.PurchaseProtectedRateEntity

/**
 * The Spendly Room database.
 * 
 * This database stores all financial transaction data locally on the device.
 * 
 * @property version Current database version. Increment this when making schema changes.
 * @property entities List of all entities (tables) in the database.
 * @property exportSchema Set to true in production to export schema for version control.
 * @property autoMigrations List of automatic migrations between versions.
 */
@Database(
    entities = [TransactionEntity::class, SubscriptionEntity::class, SubscriptionSuggestionEntity::class, ChatMessage::class, MerchantMappingEntity::class, MerchantAliasEntity::class, CategoryEntity::class, AccountBalanceEntity::class, UnrecognizedSmsEntity::class, CardEntity::class, RuleEntity::class, RuleApplicationEntity::class, ExchangeRateEntity::class, BudgetEntity::class, BudgetCategoryEntity::class, BudgetMonthSnapshotEntity::class, BudgetCategoryMonthSnapshotEntity::class, TransactionSplitEntity::class, BankNotificationEntity::class, LoanEntity::class, TransactionGroupEntity::class, ProfileEntity::class, SalaryMonthOverrideEntity::class, TransactionReceiptEntity::class, InsightsCacheEntity::class, GoalEntity::class, GoalContributionEntity::class, PrepaidExpenseEntity::class, PrepaidAllocationEntity::class, PlannedPurchaseEntity::class, PurchaseFundingEntity::class, PurchaseProtectedRateEntity::class],
    version = 73,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 68, to = 69),
        AutoMigration(from = 69, to = 70),
        AutoMigration(from = 70, to = 71),
        AutoMigration(from = 71, to = 72),
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5, spec = Migration4To5::class),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8, spec = Migration7To8::class),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11, spec = Migration10To11::class),
        AutoMigration(from = 11, to = 12),
        AutoMigration(from = 12, to = 13),
        AutoMigration(from = 14, to = 15),
        AutoMigration(from = 15, to = 16),
        AutoMigration(from = 16, to = 17),
        AutoMigration(from = 17, to = 18),
        AutoMigration(from = 18, to = 19),
        AutoMigration(from = 19, to = 20),
        // Note: v20 to v21 uses manual migration to handle nullable field change
        AutoMigration(from = 23, to = 24),
        AutoMigration(from = 24, to = 25),
        AutoMigration(from = 25, to = 26),
        AutoMigration(from = 26, to = 27),
        AutoMigration(from = 27, to = 28, spec = Migration27To28::class),
        AutoMigration(from = 28, to = 29),
        AutoMigration(from = 29, to = 30),
        AutoMigration(from = 30, to = 31),
        AutoMigration(from = 31, to = 32),
        AutoMigration(from = 32, to = 33),
        AutoMigration(from = 33, to = 34),
        AutoMigration(from = 34, to = 35, spec = Migration34To35::class),
        AutoMigration(from = 35, to = 36, spec = Migration35To36::class),
        AutoMigration(from = 36, to = 37),
        AutoMigration(from = 37, to = 38),
        // 38→39 is a manual migration (MIGRATION_38_39) registered in DatabaseModule — no AutoMigration entry needed
        AutoMigration(from = 39, to = 40),
        AutoMigration(from = 40, to = 41),
        AutoMigration(from = 41, to = 42),
        AutoMigration(from = 42, to = 43),
        AutoMigration(from = 43, to = 44, spec = Migration43To44::class),
        AutoMigration(from = 57, to = 58),
        // 58→59 is a manual migration registered in DatabaseModule (add financial_goals + goal_contributions tables)
        // 44→45 and 45→46 are manual migrations registered in DatabaseModule (add profile_id columns)
        // 46→47 is a manual migration registered in DatabaseModule (add transaction_categories table)
        // 48→49 is a manual migration registered in DatabaseModule (add salary_month_overrides table)
        // 49→50 is a manual migration registered in DatabaseModule (add transaction_receipts table)
        // 50→51 is a manual migration registered in DatabaseModule (add merchant_aliases table)
        // 51→52 is a manual migration registered in DatabaseModule (add tags column to transaction_splits)
        // 52→53 is a manual migration registered in DatabaseModule (add tags to transactions, drop transaction_categories)
        // 53→54 is a manual migration registered in DatabaseModule (add linked_transaction_id + transfer_kind to transactions)
        // 54→55 is a manual migration registered in DatabaseModule (backfill HDFC→CRED Club bill payments)
        // 55→56 is a manual migration registered in DatabaseModule (ensure Credit Card Payment category exists)
        // 56→57 is a manual migration registered in DatabaseModule (add icon column to categories)
        // 60→61 is a manual migration registered in DatabaseModule (add prepaid_expenses + prepaid_allocations tables, prepaid_expense_id column on transactions)
        AutoMigration(from = 61, to = 62),
        // 62→63 is a manual migration registered in DatabaseModule (add merchant_manually_edited + category_manually_edited columns)
        // 65→66 is a manual migration registered in DatabaseModule (add amount_manually_edited column)
        // 66→67 is a manual migration registered in DatabaseModule (add last_used_at column to merchant_aliases)
        // 67→68 is a manual migration registered in DatabaseModule (add classification override columns to transactions)
    ]
)
@TypeConverters(Converters::class)
abstract class SpendlyDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun subscriptionSuggestionDao(): SubscriptionSuggestionDao
    abstract fun chatDao(): ChatDao
    abstract fun merchantMappingDao(): MerchantMappingDao
    abstract fun merchantAliasDao(): MerchantAliasDao
    abstract fun categoryDao(): CategoryDao
    abstract fun accountBalanceDao(): AccountBalanceDao
    abstract fun unrecognizedSmsDao(): UnrecognizedSmsDao
    abstract fun cardDao(): CardDao
    abstract fun ruleDao(): RuleDao
    abstract fun ruleApplicationDao(): RuleApplicationDao
    abstract fun exchangeRateDao(): ExchangeRateDao
    abstract fun budgetDao(): BudgetDao
    abstract fun transactionSplitDao(): TransactionSplitDao
    abstract fun bankNotificationDao(): BankNotificationDao
    abstract fun loanDao(): LoanDao
    abstract fun transactionGroupDao(): TransactionGroupDao
    abstract fun budgetSnapshotDao(): BudgetSnapshotDao
    abstract fun profileDao(): ProfileDao
    abstract fun salaryMonthOverrideDao(): SalaryMonthOverrideDao
    abstract fun transactionReceiptDao(): TransactionReceiptDao
    abstract fun insightsCacheDao(): InsightsCacheDao
    abstract fun goalDao(): GoalDao
    abstract fun goalContributionDao(): GoalContributionDao
    abstract fun prepaidExpenseDao(): PrepaidExpenseDao
    abstract fun prepaidAllocationDao(): PrepaidAllocationDao
    abstract fun plannedPurchaseDao(): PlannedPurchaseDao

    companion object {
        const val DATABASE_NAME = "spendly_database"

        @Volatile
        private var INSTANCE: SpendlyDatabase? = null

        /**
         * Returns a singleton instance of the database.
         * This is used by components that don't have access to Hilt injection
         * (like BroadcastReceivers).
         */
        fun getInstance(context: android.content.Context): SpendlyDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = androidx.room.Room.databaseBuilder(
                    context.applicationContext,
                    SpendlyDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(
                        MIGRATION_12_14,
                        MIGRATION_13_14,
                        MIGRATION_14_15,
                        MIGRATION_20_21,
                        MIGRATION_21_22,
                        MIGRATION_22_23,
                        MIGRATION_38_39,
                        MIGRATION_44_45,
                        MIGRATION_45_46,
                        MIGRATION_46_47,
                        MIGRATION_47_48,
                        MIGRATION_48_49,
                        MIGRATION_49_50,
                        MIGRATION_50_51,
                        MIGRATION_51_52,
                        MIGRATION_52_53,
                        MIGRATION_53_54,
                        MIGRATION_58_59,
                        MIGRATION_59_60,
                        MIGRATION_60_61,
                        MIGRATION_62_63,
                        MIGRATION_63_64,
                        MIGRATION_64_65,
                        MIGRATION_65_66,
                        MIGRATION_66_67,
                        MIGRATION_67_68
                    )
                    .build()
                INSTANCE = instance
                instance
            }
        }

        /**
         * Sets the singleton instance. Called by Hilt module to ensure
         * the same instance is used throughout the app.
         */
        fun setInstance(database: SpendlyDatabase) {
            INSTANCE = database
        }

        /**
         * Manual migration from version 1 to 2.
         * Example of how to write manual migrations when auto-migration isn't sufficient.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Example: Add a new column
                // db.execSQL("ALTER TABLE transactions ADD COLUMN tags TEXT")
            }
        }
        
        /**
         * Manual migration from version 13 to 14.
         * Adds is_deleted column and unique constraint, handling existing duplicates.
         */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Check if sms_sender column already exists in transactions table
                val cursor = db.query("PRAGMA table_info(transactions)")
                var hasSenderColumn = false
                while (cursor.moveToNext()) {
                    val nameIndex = cursor.getColumnIndex("name")
                    if (nameIndex == -1) continue
                    val columnName = cursor.getString(nameIndex)
                    if (columnName == "sms_sender") {
                        hasSenderColumn = true
                        break
                    }
                }
                cursor.close()
                
                // Add sms_sender column to transactions table only if it doesn't exist
                if (!hasSenderColumn) {
                    db.execSQL("ALTER TABLE transactions ADD COLUMN sms_sender TEXT")
                }
                
                // Check if is_deleted column already exists in unrecognized_sms table
                val cursor2 = db.query("PRAGMA table_info(unrecognized_sms)")
                var hasIsDeletedColumn = false
                while (cursor2.moveToNext()) {
                    val nameIndex2 = cursor2.getColumnIndex("name")
                    if (nameIndex2 == -1) continue
                    val columnName = cursor2.getString(nameIndex2)
                    if (columnName == "is_deleted") {
                        hasIsDeletedColumn = true
                        break
                    }
                }
                cursor2.close()
                
                // Only proceed with unrecognized_sms migration if needed
                if (!hasIsDeletedColumn) {
                    // First, add the is_deleted column with default value
                    db.execSQL("ALTER TABLE unrecognized_sms ADD COLUMN is_deleted INTEGER NOT NULL DEFAULT 0")
                    
                    // Create a temporary table with the new schema (including unique constraint)
                    db.execSQL("""
                        CREATE TABLE unrecognized_sms_new (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            sender TEXT NOT NULL,
                            sms_body TEXT NOT NULL,
                            received_at TEXT NOT NULL,
                            reported INTEGER NOT NULL,
                            is_deleted INTEGER NOT NULL DEFAULT 0,
                            created_at TEXT NOT NULL
                        )
                    """)
                    
                    // Copy data from old table, keeping only the most recent of duplicates
                    db.execSQL("""
                        INSERT INTO unrecognized_sms_new (id, sender, sms_body, received_at, reported, is_deleted, created_at)
                        SELECT id, sender, sms_body, received_at, reported, is_deleted, created_at
                        FROM unrecognized_sms
                        WHERE id IN (
                            SELECT MAX(id)
                            FROM unrecognized_sms
                            GROUP BY sender, sms_body
                        )
                    """)
                    
                    // Drop the old table
                    db.execSQL("DROP TABLE unrecognized_sms")
                    
                    // Rename the new table to the original name
                    db.execSQL("ALTER TABLE unrecognized_sms_new RENAME TO unrecognized_sms")
                    
                    // Create the unique index
                    db.execSQL("CREATE UNIQUE INDEX index_unrecognized_sms_sender_sms_body ON unrecognized_sms (sender, sms_body)")
                }
            }
        }
        
        /**
         * Manual migration from version 12 to 14.
         * Handles direct upgrade from 12 to 14, combining migrations 12->13 and 13->14.
         */
        val MIGRATION_12_14 = object : Migration(12, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Same as MIGRATION_13_14 since we need to handle both cases
                MIGRATION_13_14.migrate(db)
            }
        }
        
        /**
         * Manual migration from version 14 to 15.
         * Adds sms_body column to subscriptions table.
         */
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Add sms_body column to subscriptions table
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN sms_body TEXT")
            }
        }
        
        /**
         * Manual migration from version 20 to 21.
         * Makes next_payment_date nullable in subscriptions table.
         * This fixes the issue where v2.15.18 had non-nullable field but v2.15.19+ needs nullable.
         */
        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // SQLite doesn't support ALTER COLUMN, so we need to recreate the table
                // Step 1: Create new subscriptions table with nullable next_payment_date
                db.execSQL("""
                    CREATE TABLE subscriptions_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        merchant_name TEXT NOT NULL,
                        amount TEXT NOT NULL,
                        next_payment_date TEXT,
                        state TEXT NOT NULL,
                        bank_name TEXT,
                        umn TEXT,
                        category TEXT,
                        sms_body TEXT,
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL
                    )
                """)
                
                // Step 2: Copy data from old table to new table
                db.execSQL("""
                    INSERT INTO subscriptions_new (id, merchant_name, amount, next_payment_date, state, bank_name, umn, category, sms_body, created_at, updated_at)
                    SELECT id, merchant_name, amount, next_payment_date, state, bank_name, umn, category, sms_body, created_at, updated_at
                    FROM subscriptions
                """)
                
                // Step 3: Drop old table
                db.execSQL("DROP TABLE subscriptions")
                
                // Step 4: Rename new table to original name
                db.execSQL("ALTER TABLE subscriptions_new RENAME TO subscriptions")
            }
        }

        /**
         * Manual migration from version 21 to 22.
         * Adds transaction_rules and rule_applications tables for the rule engine.
         * Note: This migration is kept for users who might be on v21.
         */
        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Create transaction_rules table
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS transaction_rules (
                        id TEXT PRIMARY KEY NOT NULL,
                        name TEXT NOT NULL,
                        description TEXT,
                        priority INTEGER NOT NULL,
                        conditions TEXT NOT NULL,
                        actions TEXT NOT NULL,
                        is_active INTEGER NOT NULL,
                        is_system_template INTEGER NOT NULL,
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL
                    )
                """)

                // Create indices for transaction_rules
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_rules_priority_is_active ON transaction_rules (priority, is_active)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_rules_name ON transaction_rules (name)")

                // Create rule_applications table
                db.execSQL("""
                    CREATE TABLE rule_applications (
                        id TEXT PRIMARY KEY NOT NULL,
                        rule_id TEXT NOT NULL,
                        rule_name TEXT NOT NULL,
                        transaction_id TEXT NOT NULL,
                        fields_modified TEXT NOT NULL,
                        applied_at TEXT NOT NULL,
                        FOREIGN KEY(rule_id) REFERENCES transaction_rules(id) ON DELETE CASCADE,
                        FOREIGN KEY(transaction_id) REFERENCES transactions(id) ON DELETE CASCADE
                    )
                """)

                // Create indices for rule_applications
                db.execSQL("CREATE INDEX IF NOT EXISTS index_rule_applications_rule_id ON rule_applications (rule_id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_rule_applications_transaction_id ON rule_applications (transaction_id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_rule_applications_applied_at ON rule_applications (applied_at)")
            }
        }

        /**
         * Manual migration from version 22 to 23.
         * Adds transaction_rules and rule_applications tables for the rule engine.
         * This is for users who were already on v22 before the rules feature was added.
         */
        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Drop table if exists to ensure clean state
                db.execSQL("DROP TABLE IF EXISTS transaction_rules")
                db.execSQL("DROP TABLE IF EXISTS rule_applications")

                // Create transaction_rules table with all required columns
                db.execSQL("""
                    CREATE TABLE transaction_rules (
                        id TEXT PRIMARY KEY NOT NULL,
                        name TEXT NOT NULL,
                        description TEXT,
                        priority INTEGER NOT NULL,
                        conditions TEXT NOT NULL,
                        actions TEXT NOT NULL,
                        is_active INTEGER NOT NULL,
                        is_system_template INTEGER NOT NULL,
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL
                    )
                """)

                // Create indices for transaction_rules
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_rules_priority_is_active ON transaction_rules (priority, is_active)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transaction_rules_name ON transaction_rules (name)")

                // Create rule_applications table
                db.execSQL("""
                    CREATE TABLE rule_applications (
                        id TEXT PRIMARY KEY NOT NULL,
                        rule_id TEXT NOT NULL,
                        rule_name TEXT NOT NULL,
                        transaction_id TEXT NOT NULL,
                        fields_modified TEXT NOT NULL,
                        applied_at TEXT NOT NULL,
                        FOREIGN KEY(rule_id) REFERENCES transaction_rules(id) ON DELETE CASCADE,
                        FOREIGN KEY(transaction_id) REFERENCES transactions(id) ON DELETE CASCADE
                    )
                """)

                // Create indices for rule_applications
                db.execSQL("CREATE INDEX IF NOT EXISTS index_rule_applications_rule_id ON rule_applications (rule_id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_rule_applications_transaction_id ON rule_applications (transaction_id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_rule_applications_applied_at ON rule_applications (applied_at)")
            }
        }

        val MIGRATION_44_45 = object : Migration(44, 45) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `account_balances` ADD COLUMN `profile_id` INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_45_46 = object : Migration(45, 46) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `profile_id` INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_46_47 = object : Migration(46, 47) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `transaction_categories` (
                        `transaction_id` INTEGER NOT NULL,
                        `category_name` TEXT NOT NULL,
                        `created_at` TEXT NOT NULL,
                        PRIMARY KEY(`transaction_id`, `category_name`)
                    )
                """.trimIndent())
            }
        }

        val MIGRATION_47_48 = object : Migration(47, 48) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `is_excluded_from_tracking` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_48_49 = object : Migration(48, 49) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `salary_month_overrides` (
                        `year_month` TEXT NOT NULL,
                        `start_day` INTEGER NOT NULL,
                        PRIMARY KEY(`year_month`)
                    )
                """.trimIndent())
            }
        }

        val MIGRATION_49_50 = object : Migration(49, 50) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `transaction_receipts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `transaction_id` INTEGER NOT NULL,
                        `file_path` TEXT NOT NULL,
                        `created_at` TEXT NOT NULL,
                        FOREIGN KEY(`transaction_id`) REFERENCES `transactions`(`id`) ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transaction_receipts_transaction_id` ON `transaction_receipts` (`transaction_id`)")
                // Migrate existing single-receipt data into the new table
                db.execSQL("""
                    INSERT INTO `transaction_receipts` (`transaction_id`, `file_path`, `created_at`)
                    SELECT `id`, `receipt_path`, datetime('now')
                    FROM `transactions`
                    WHERE `receipt_path` IS NOT NULL
                """.trimIndent())
            }
        }

        val MIGRATION_50_51 = object : Migration(50, 51) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `merchant_aliases` (
                        `source_merchant` TEXT NOT NULL,
                        `display_name` TEXT NOT NULL,
                        `created_at` TEXT NOT NULL,
                        `updated_at` TEXT NOT NULL,
                        PRIMARY KEY(`source_merchant`)
                    )
                """.trimIndent())
            }
        }

        val MIGRATION_51_52 = object : Migration(51, 52) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transaction_splits` ADD COLUMN `tags` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_52_53 = object : Migration(52, 53) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Add tags column to transactions
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `tags` TEXT NOT NULL DEFAULT ''")
                // Migrate existing secondary category labels (non-primary) to tags
                db.execSQL("""
                    UPDATE `transactions`
                    SET `tags` = (
                        SELECT GROUP_CONCAT(tc.category_name, ',')
                        FROM `transaction_categories` tc
                        WHERE tc.transaction_id = `transactions`.id
                          AND tc.category_name != `transactions`.category
                    )
                    WHERE EXISTS (
                        SELECT 1 FROM `transaction_categories` tc
                        WHERE tc.transaction_id = `transactions`.id
                          AND tc.category_name != `transactions`.category
                    )
                """.trimIndent())
                // Drop the old junction table
                db.execSQL("DROP TABLE IF EXISTS `transaction_categories`")
            }
        }

        /**
         * Manual migration from version 53 to 54.
         * - Adds `linked_transaction_id` and `transfer_kind` columns to `transactions`.
         * - Creates an index on `linked_transaction_id`.
         * - Backfills existing rows tagged as Credit Card Payment to TRANSFER + CC_BILL_PAYMENT
         *   so spending totals stop double-counting credit card bill payments.
         */
        val MIGRATION_53_54 = object : Migration(53, 54) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `linked_transaction_id` INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `transfer_kind` TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_linked_transaction_id` ON `transactions` (`linked_transaction_id`)")

                // Reclassify existing EXPENSE rows already tagged as Credit Card Payment.
                // These are the bill-payment debit legs that HDFC/JioPay etc. recorded as EXPENSE,
                // which caused double-counting alongside the CREDIT (purchase) rows.
                db.execSQL(
                    """
                    UPDATE `transactions`
                    SET `transaction_type` = 'TRANSFER',
                        `transfer_kind` = 'CC_BILL_PAYMENT'
                    WHERE `is_deleted` = 0
                      AND `transaction_type` = 'EXPENSE'
                      AND `category` = 'Credit Card Payment'
                    """.trimIndent()
                )

                // Reclassify legacy SBI CC `INCOME` rows where the account belongs to a known credit card.
                // (SBIBankParser used to mark "payment of X credited to your SBI Credit Card" as INCOME.)
                db.execSQL(
                    """
                    UPDATE `transactions`
                    SET `transaction_type` = 'TRANSFER',
                        `transfer_kind` = 'CC_BILL_PAYMENT'
                    WHERE `is_deleted` = 0
                      AND `transaction_type` = 'INCOME'
                      AND `account_number` IS NOT NULL
                      AND EXISTS (
                          SELECT 1 FROM `account_balances` ab
                          WHERE ab.bank_name = `transactions`.bank_name
                            AND ab.account_last4 = `transactions`.account_number
                            AND ab.is_credit_card = 1
                      )
                      AND (
                          LOWER(IFNULL(`sms_body`, '')) LIKE '%payment of%credited to your%credit card%'
                          OR LOWER(IFNULL(`sms_body`, '')) LIKE '%payment%received%credit card%'
                      )
                    """.trimIndent()
                )
            }
        }

        /**
         * Manual migration from version 54 to 55.
         * Reclassifies HDFC (and similar) debits to CRED / CRED Club that were saved as
         * EXPENSE because the SMS says "To CRED Club" without "credit card".
         */
        val MIGRATION_54_55 = object : Migration(54, 55) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    UPDATE `transactions`
                    SET `transaction_type` = 'TRANSFER',
                        `transfer_kind` = 'CC_BILL_PAYMENT',
                        `category` = 'Credit Card Payment'
                    WHERE `is_deleted` = 0
                      AND `transaction_type` = 'EXPENSE'
                      AND (
                          LOWER(`merchant_name`) IN ('cred', 'cred club')
                          OR LOWER(IFNULL(`sms_body`, '')) LIKE '%to cred club%'
                          OR LOWER(IFNULL(`sms_body`, '')) LIKE '% to cred %'
                      )
                    """.trimIndent()
                )
            }
        }

        /**
         * Ensures the "Credit Card Payment" expense category exists so pickers and chips can show it.
         */
        val MIGRATION_55_56 = object : Migration(55, 56) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO categories (name, color, is_system, is_income, display_order, created_at, updated_at)
                    VALUES ('Credit Card Payment', '#004C8F', 1, 0, 998, datetime('now'), datetime('now'))
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_56_57 = object : Migration(56, 57) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `categories` ADD COLUMN `icon` TEXT DEFAULT NULL")
                categoryIconBackfill.forEach { (name, iconKey) ->
                    db.execSQL(
                        "UPDATE categories SET icon = ? WHERE name = ? AND icon IS NULL",
                        arrayOf(iconKey, name)
                    )
                }
            }

            private val categoryIconBackfill = mapOf(
                "Food & Dining" to "restaurant",
                "Groceries" to "shopping_cart",
                "Transportation" to "directions_car",
                "Shopping" to "shopping_bag",
                "Bills & Utilities" to "receipt",
                "Entertainment" to "movie_filter",
                "Healthcare" to "local_hospital",
                "Investments" to "trending_up",
                "Banking" to "account_balance",
                "Personal Care" to "face",
                "Education" to "school",
                "Mobile" to "smartphone",
                "Fitness" to "fitness_center",
                "Insurance" to "shield",
                "Travel" to "flight",
                "Salary" to "payments",
                "Income" to "add_circle",
                "Others" to "category",
                "Credit Card Payment" to "credit_card",
                "Tax" to "account_balance_wallet",
                "Bank Charges" to "money_off",
            )
        }

        val MIGRATION_58_59 = object : Migration(58, 59) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `financial_goals` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT,
                        `goal_type` TEXT NOT NULL,
                        `status` TEXT NOT NULL DEFAULT 'ACTIVE',
                        `target_amount` TEXT NOT NULL,
                        `current_amount` TEXT NOT NULL DEFAULT '0',
                        `target_date` TEXT NOT NULL,
                        `currency` TEXT NOT NULL DEFAULT 'INR',
                        `color` TEXT NOT NULL DEFAULT '#4CAF50',
                        `tracking_mode` TEXT NOT NULL DEFAULT 'MANUAL_DEPOSIT',
                        `auto_track_categories` TEXT NOT NULL DEFAULT '',
                        `created_at` TEXT NOT NULL,
                        `updated_at` TEXT NOT NULL,
                        `completed_at` TEXT
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_financial_goals_status` ON `financial_goals` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_financial_goals_goal_type` ON `financial_goals` (`goal_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_financial_goals_target_date` ON `financial_goals` (`target_date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_financial_goals_created_at` ON `financial_goals` (`created_at`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `goal_contributions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `goal_id` INTEGER NOT NULL,
                        `transaction_id` INTEGER DEFAULT NULL,
                        `amount` TEXT NOT NULL,
                        `note` TEXT,
                        `contributed_at` TEXT NOT NULL,
                        `source` TEXT NOT NULL DEFAULT 'MANUAL_DEPOSIT',
                        FOREIGN KEY(`goal_id`) REFERENCES `financial_goals`(`id`) ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_goal_contributions_goal_id` ON `goal_contributions` (`goal_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_goal_contributions_transaction_id` ON `goal_contributions` (`transaction_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_goal_contributions_contributed_at` ON `goal_contributions` (`contributed_at`)")
            }
        }

        val MIGRATION_59_60 = object : Migration(59, 60) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `financial_goals` ADD COLUMN `custom_type_name` TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_60_61 = object : Migration(60, 61) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `prepaid_expenses` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `source_transaction_id` INTEGER NOT NULL,
                        `merchant_name` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `total_amount` TEXT NOT NULL,
                        `currency` TEXT NOT NULL DEFAULT 'INR',
                        `start_date` TEXT NOT NULL,
                        `total_months` INTEGER NOT NULL,
                        `end_date` TEXT NOT NULL,
                        `status` TEXT NOT NULL DEFAULT 'ACTIVE',
                        `notes` TEXT,
                        `profile_id` INTEGER DEFAULT NULL,
                        `created_at` TEXT NOT NULL,
                        `updated_at` TEXT NOT NULL,
                        `cancelled_at` TEXT DEFAULT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_prepaid_expenses_source_transaction_id` ON `prepaid_expenses` (`source_transaction_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_prepaid_expenses_status` ON `prepaid_expenses` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_prepaid_expenses_start_date` ON `prepaid_expenses` (`start_date`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_prepaid_expenses_end_date` ON `prepaid_expenses` (`end_date`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `prepaid_allocations` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `prepaid_expense_id` INTEGER NOT NULL,
                        `period_year_month` TEXT NOT NULL,
                        `allocated_amount` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `status` TEXT NOT NULL DEFAULT 'PENDING',
                        `recognized_at` TEXT DEFAULT NULL,
                        `created_at` TEXT NOT NULL,
                        `updated_at` TEXT NOT NULL,
                        FOREIGN KEY(`prepaid_expense_id`) REFERENCES `prepaid_expenses`(`id`) ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_prepaid_allocations_prepaid_expense_id` ON `prepaid_allocations` (`prepaid_expense_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_prepaid_allocations_period_year_month` ON `prepaid_allocations` (`period_year_month`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_prepaid_allocations_status` ON `prepaid_allocations` (`status`)")

                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `prepaid_expense_id` INTEGER DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_prepaid_expense_id` ON `transactions` (`prepaid_expense_id`)")
            }
        }

        val MIGRATION_62_63 = object : Migration(62, 63) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `merchant_manually_edited` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `category_manually_edited` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_63_64 = object : Migration(63, 64) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `transaction_type_manually_edited` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_64_65 = object : Migration(64, 65) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `refund_of_transaction_id` INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `refund_link_manually_edited` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_refund_of_transaction_id` ON `transactions` (`refund_of_transaction_id`)")
            }
        }

        val MIGRATION_65_66 = object : Migration(65, 66) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `amount_manually_edited` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_66_67 = object : Migration(66, 67) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Track when a merchant alias was last applied to an SMS/transaction
                db.execSQL("ALTER TABLE `merchant_aliases` ADD COLUMN `last_used_at` TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_67_68 = object : Migration(67, 68) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Persist user corrections of the inferred classification.
                // NULL means "no override"; the inference remains the fallback.
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `spending_nature_override` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `spending_flexibility_override` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `beneficiary_override` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `recurrence_override` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `subcategory_override` TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_72_73 = object : Migration(72, 73) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS subscription_suggestions (
                        `key` TEXT NOT NULL PRIMARY KEY,
                        merchant TEXT NOT NULL,
                        currency TEXT NOT NULL,
                        amount TEXT NOT NULL,
                        nextPayment TEXT NOT NULL,
                        observedAt TEXT NOT NULL,
                        transactionId INTEGER,
                        category TEXT,
                        bank TEXT,
                        mandateId TEXT,
                        smsBody TEXT,
                        status TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_transactions_merchant_name_date_time ON transactions(merchant_name, date_time)"
                )
            }
        }

        val MIGRATION_38_39 = object : Migration(38, 39) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Add receipt_path to transactions if missing
                if (!hasColumn(db, "transactions", "receipt_path")) {
                    db.execSQL("ALTER TABLE `transactions` ADD COLUMN `receipt_path` TEXT DEFAULT NULL")
                }
                // Add statement_day to account_balances if missing (added in main's v38)
                if (!hasColumn(db, "account_balances", "statement_day")) {
                    db.execSQL("ALTER TABLE `account_balances` ADD COLUMN `statement_day` INTEGER DEFAULT NULL")
                }
            }

            private fun hasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
                val cursor = db.query("PRAGMA table_info($table)")
                try {
                    while (cursor.moveToNext()) {
                        val nameIndex = cursor.getColumnIndex("name")
                        if (nameIndex != -1 && cursor.getString(nameIndex) == column) {
                            return true
                        }
                    }
                } finally {
                    cursor.close()
                }
                return false
            }
        }
    }
    
    /**
     * Example AutoMigrationSpec for renaming tables or columns.
     * Uncomment and modify when needed.
     */
    // @RenameTable(fromTableName = "transactions", toTableName = "user_transactions")
    // @RenameColumn(
    //     tableName = "transactions",
    //     fromColumnName = "merchant_name", 
    //     toColumnName = "vendor_name"
    // )
    // class Migration1To2 : AutoMigrationSpec {
    //     override fun onPostMigrate(db: SupportSQLiteDatabase) {
    //         // Perform additional operations after migration if needed
    //         // Example: Update default values, create indexes, etc.
    //     }
    // }
}

/**
 * Migration from version 4 to 5.
 * - Removes sessionId column from chat_messages table
 * - Adds isSystemPrompt column to chat_messages table
 */
@DeleteColumn.Entries(
    DeleteColumn(
        tableName = "chat_messages",
        columnName = "sessionId"
    )
)
class Migration4To5 : AutoMigrationSpec

/**
 * Migration from version 7 to 8.
 * - Adds categories table with default categories
 */
class Migration7To8 : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        super.onPostMigrate(db)
        
        // Insert default categories
        val categories = listOf(
            Triple("Food & Dining", "#FC8019", false),
            Triple("Groceries", "#5AC85A", false),
            Triple("Transportation", "#000000", false),
            Triple("Shopping", "#FF9900", false),
            Triple("Bills & Utilities", "#4CAF50", false),
            Triple("Entertainment", "#E50914", false),
            Triple("Healthcare", "#10847E", false),
            Triple("Investments", "#00D09C", false),
            Triple("Banking", "#004C8F", false),
            Triple("Personal Care", "#6A4C93", false),
            Triple("Education", "#673AB7", false),
            Triple("Mobile", "#2A3890", false),
            Triple("Fitness", "#FF3278", false),
            Triple("Insurance", "#0066CC", false),
            Triple("Travel", "#00BCD4", false),
            Triple("Salary", "#4CAF50", true),
            Triple("Income", "#4CAF50", true),
            Triple("Others", "#757575", false)
        )
        
        categories.forEachIndexed { index, (name, color, isIncome) ->
            db.execSQL("""
                INSERT INTO categories (name, color, is_system, is_income, display_order, created_at, updated_at)
                VALUES (?, ?, 1, ?, ?, datetime('now'), datetime('now'))
            """.trimIndent(), arrayOf<Any>(name, color, if (isIncome) 1 else 0, index + 1))
        }
    }
}

/**
 * Migration from version 10 to 11.
 * - Adds account_balances table for tracking account balance history
 * - Migrates existing balance data from transactions table
 */
class Migration10To11 : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        super.onPostMigrate(db)

        // Migrate existing balance data from transactions table
        db.execSQL("""
            INSERT INTO account_balances (bank_name, account_last4, balance, timestamp, transaction_id, created_at)
            SELECT
                bank_name,
                account_number,
                balance_after,
                date_time,
                id,
                created_at
            FROM transactions
            WHERE balance_after IS NOT NULL
                AND bank_name IS NOT NULL
                AND account_number IS NOT NULL
        """.trimIndent())
    }
}

/**
 * Migration from version 27 to 28.
 * - Adds account_type column to account_balances table
 * - Migrates existing accounts: isCreditCard=true → CREDIT, others → SAVINGS
 */
class Migration27To28 : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        super.onPostMigrate(db)

        // Update existing credit card accounts
        db.execSQL("""
            UPDATE account_balances
            SET account_type = 'CREDIT'
            WHERE is_credit_card = 1
        """)

        // Update existing non-credit accounts to SAVINGS (default)
        db.execSQL("""
            UPDATE account_balances
            SET account_type = 'SAVINGS'
            WHERE is_credit_card = 0 AND account_type IS NULL
        """)
    }
}

class Migration34To35 : AutoMigrationSpec

@DeleteTable.Entries(
    DeleteTable(tableName = "category_budget_limits")
)
class Migration35To36 : AutoMigrationSpec

class Migration43To44 : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        super.onPostMigrate(db)
        db.execSQL("INSERT OR IGNORE INTO profiles (id, name, color_hex, sort_order) VALUES (1, 'Personal', '#4CAF50', 0)")
        db.execSQL("INSERT OR IGNORE INTO profiles (id, name, color_hex, sort_order) VALUES (2, 'Business', '#2196F3', 1)")
    }
}
