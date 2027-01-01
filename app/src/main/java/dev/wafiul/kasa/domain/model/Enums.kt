package dev.wafiul.kasa.domain.model

enum class TransactionType { EXPENSE, INCOME, TRANSFER, DEBT, RECEIVABLE }

enum class TransactionStatus { PENDING, CONFIRMED, IGNORED, DELETED }

enum class Direction { IN, OUT }

enum class AccountType { BANK, EWALLET, CASH }
