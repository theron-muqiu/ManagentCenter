// 由 tools/generate_contracts.py 依据 tools/contracts/catalog 生成，禁止手改。

/** 用户状态，与后端 UserStatus 编码一致。 */
export const USER_STATUS = { DISABLED: 0, ENABLED: 1 } as const
export type UserStatus = typeof USER_STATUS[keyof typeof USER_STATUS]

/** 记录结果，与后端 LogResult 编码一致。 */
export const LOG_RESULT = { FAILURE: 0, SUCCESS: 1 } as const
export type LogResult = typeof LOG_RESULT[keyof typeof LOG_RESULT]

/** 权限类型，与后端 PermissionType 编码一致。 */
export const PERMISSION_TYPE = { MENU: 0, PAGE: 1, ACTION: 2 } as const
export type PermissionType = typeof PERMISSION_TYPE[keyof typeof PERMISSION_TYPE]

/** 操作目标类型，与后端 TargetType 编码一致。 */
export const TARGET_TYPE = { USER: 0, ROLE: 1, IMPORT_BATCH: 2 } as const
export type TargetType = typeof TARGET_TYPE[keyof typeof TARGET_TYPE]

/** 操作类型，与后端 OperationType 编码一致。 */
export const OPERATION_TYPE = { CREATE: 0, EDIT: 1, STATUS: 2, DELETE: 3, CHANGE_PASSWORD: 4, RESET_PASSWORD: 5, ASSIGN_ROLE: 6, ASSIGN_PERMISSION: 7, EXPORT: 8, IMPORT: 9, CONFIRM: 10, CANCEL: 11 } as const
export type OperationType = typeof OPERATION_TYPE[keyof typeof OPERATION_TYPE]

/** 启用状态，与后端 EnableStatus 编码一致。 */
export const ENABLE_STATUS = { DISABLED: 0, ENABLED: 1 } as const
export type EnableStatus = typeof ENABLE_STATUS[keyof typeof ENABLE_STATUS]

/** 交易类型，与后端 TransactionType 编码一致。 */
export const TRANSACTION_TYPE = { INCOME: 0, EXPENSE: 1, TRANSFER: 2, REFUND: 3, ADJUSTMENT: 4 } as const
export type TransactionType = typeof TRANSACTION_TYPE[keyof typeof TRANSACTION_TYPE]

/** 交易来源，与后端 TransactionSource 编码一致。 */
export const TRANSACTION_SOURCE = { MANUAL: 0, WECHAT: 1, ALIPAY: 2, PSBC: 3, CITIC_CREDIT: 4 } as const
export type TransactionSource = typeof TRANSACTION_SOURCE[keyof typeof TRANSACTION_SOURCE]

/** 账户类型，与后端 AccountType 编码一致。 */
export const ACCOUNT_TYPE = { CASH: 0, BANK: 1, E_WALLET: 2, OTHER: 3 } as const
export type AccountType = typeof ACCOUNT_TYPE[keyof typeof ACCOUNT_TYPE]

/** 分类类型，与后端 CategoryType 编码一致。 */
export const CATEGORY_TYPE = { INCOME: 0, EXPENSE: 1 } as const
export type CategoryType = typeof CATEGORY_TYPE[keyof typeof CATEGORY_TYPE]

/** 流水方向，与后端 EntryDirection 编码一致。 */
export const ENTRY_DIRECTION = { IN: 0, OUT: 1 } as const
export type EntryDirection = typeof ENTRY_DIRECTION[keyof typeof ENTRY_DIRECTION]

/** 调整方向，与后端 AdjustmentDirection 编码一致。 */
export const ADJUSTMENT_DIRECTION = { INCREASE: 0, DECREASE: 1 } as const
export type AdjustmentDirection = typeof ADJUSTMENT_DIRECTION[keyof typeof ADJUSTMENT_DIRECTION]

/** 预算范围，与后端 BudgetScope 编码一致。 */
export const BUDGET_SCOPE = { TOTAL: 0, CATEGORY: 1 } as const
export type BudgetScope = typeof BUDGET_SCOPE[keyof typeof BUDGET_SCOPE]

/** 预算使用状态，与后端 BudgetStatus 编码一致。 */
export const BUDGET_STATUS = { NORMAL: 0, NEAR: 1, EXCEEDED: 2 } as const
export type BudgetStatus = typeof BUDGET_STATUS[keyof typeof BUDGET_STATUS]

/** 导入平台，与后端 ImportPlatform 编码一致。 */
export const IMPORT_PLATFORM = { WECHAT: 1, ALIPAY: 2, PSBC: 3, CITIC_CREDIT: 4 } as const
export type ImportPlatform = typeof IMPORT_PLATFORM[keyof typeof IMPORT_PLATFORM]

/** 导入批次状态，与后端 ImportBatchState 编码一致。 */
export const IMPORT_BATCH_STATE = { UPLOADING: 0, PARSING: 1, PREVIEW: 2, COMMITTING: 3, COMPLETED: 4, PARTIAL: 5, FAILED: 6, CANCELLED: 7, EXPIRED: 8 } as const
export type ImportBatchState = typeof IMPORT_BATCH_STATE[keyof typeof IMPORT_BATCH_STATE]

/** 导入条目校验状态，与后端 ImportValidationState 编码一致。 */
export const IMPORT_VALIDATION_STATE = { READY: 0, NEEDS_INPUT: 1, DUPLICATE: 2, INVALID: 3 } as const
export type ImportValidationState = typeof IMPORT_VALIDATION_STATE[keyof typeof IMPORT_VALIDATION_STATE]

/** 导入条目决策，与后端 ImportDecision 编码一致。 */
export const IMPORT_DECISION = { IMPORT: 0, LINK: 1, SKIP: 2 } as const
export type ImportDecision = typeof IMPORT_DECISION[keyof typeof IMPORT_DECISION]

/** 导入条目处理状态，与后端 ImportProcessingState 编码一致。 */
export const IMPORT_PROCESSING_STATE = { PENDING: 0, CREATED: 1, LINKED: 2, SKIPPED: 3, FAILED: 4 } as const
export type ImportProcessingState = typeof IMPORT_PROCESSING_STATE[keyof typeof IMPORT_PROCESSING_STATE]

/** 来源事件类型，与后端 SourceEventKind 编码一致。 */
export const SOURCE_EVENT_KIND = { UNKNOWN: 0, PAYMENT: 1, REFUND: 2, TRANSFER: 3 } as const
export type SourceEventKind = typeof SOURCE_EVENT_KIND[keyof typeof SOURCE_EVENT_KIND]

/** 来源交易状态，与后端 SourceTransactionStatus 编码一致。 */
export const SOURCE_TRANSACTION_STATUS = { UNKNOWN: 0, SUCCEEDED: 1, REFUNDED: 2, CLOSED: 3, FAILED: 4, PENDING: 5, PARTIALLY_REFUNDED: 6 } as const
export type SourceTransactionStatus = typeof SOURCE_TRANSACTION_STATUS[keyof typeof SOURCE_TRANSACTION_STATUS]

/** 来源登记状态，与后端 SourceRegistryState 编码一致。 */
export const SOURCE_REGISTRY_STATE = { ACTIVE: 0, SOFT_DELETED: 1, TOMBSTONE: 2 } as const
export type SourceRegistryState = typeof SOURCE_REGISTRY_STATE[keyof typeof SOURCE_REGISTRY_STATE]

/** 导入操作类型，与后端 ImportOperationKind 编码一致。 */
export const IMPORT_OPERATION_KIND = { UPLOAD: 0, CONFIRM: 1 } as const
export type ImportOperationKind = typeof IMPORT_OPERATION_KIND[keyof typeof IMPORT_OPERATION_KIND]

/** 导入操作状态，与后端 ImportOperationState 编码一致。 */
export const IMPORT_OPERATION_STATE = { QUEUED: 0, RUNNING: 1, SUCCEEDED: 2, PARTIAL: 3, FAILED: 4 } as const
export type ImportOperationState = typeof IMPORT_OPERATION_STATE[keyof typeof IMPORT_OPERATION_STATE]

/** 批量条目结果，与后端 BatchItemOutcome 编码一致。 */
export const BATCH_ITEM_OUTCOME = { SUCCEEDED: 0, FAILED: 1, UNPROCESSED: 2 } as const
export type BatchItemOutcome = typeof BATCH_ITEM_OUTCOME[keyof typeof BATCH_ITEM_OUTCOME]

/** 疑似重复核对结论，与后端 DuplicateReviewResolution 编码一致。 */
export const DUPLICATE_REVIEW_RESOLUTION = { UNREVIEWED: 0, DISTINCT_CONFIRMED: 1 } as const
export type DuplicateReviewResolution = typeof DUPLICATE_REVIEW_RESOLUTION[keyof typeof DUPLICATE_REVIEW_RESOLUTION]

/** 隐私迁移阶段，与后端 PrivacyMigrationState 编码一致。 */
export const PRIVACY_MIGRATION_STATE = { PREPARED: 0, BACKFILLED: 1, SWITCHED: 2, CLEANUP_APPROVED: 3 } as const
export type PrivacyMigrationState = typeof PRIVACY_MIGRATION_STATE[keyof typeof PRIVACY_MIGRATION_STATE]

export const UserStatusLabel: Record<number, string> = { [USER_STATUS.DISABLED]: '停用', [USER_STATUS.ENABLED]: '启用' }
export const LogResultLabel: Record<number, string> = { [LOG_RESULT.FAILURE]: '失败', [LOG_RESULT.SUCCESS]: '成功' }
export const PermissionTypeLabel: Record<number, string> = { [PERMISSION_TYPE.MENU]: '菜单', [PERMISSION_TYPE.PAGE]: '页面', [PERMISSION_TYPE.ACTION]: '操作' }
export const TargetTypeLabel: Record<number, string> = { [TARGET_TYPE.USER]: '用户', [TARGET_TYPE.ROLE]: '角色', [TARGET_TYPE.IMPORT_BATCH]: '导入批次' }
export const OperationTypeLabel: Record<number, string> = { [OPERATION_TYPE.CREATE]: '新增', [OPERATION_TYPE.EDIT]: '编辑', [OPERATION_TYPE.STATUS]: '状态变更', [OPERATION_TYPE.DELETE]: '删除', [OPERATION_TYPE.CHANGE_PASSWORD]: '本人改密', [OPERATION_TYPE.RESET_PASSWORD]: '重置密码', [OPERATION_TYPE.ASSIGN_ROLE]: '分配角色', [OPERATION_TYPE.ASSIGN_PERMISSION]: '分配权限', [OPERATION_TYPE.EXPORT]: '数据导出', [OPERATION_TYPE.IMPORT]: '账单导入', [OPERATION_TYPE.CONFIRM]: '确认入账', [OPERATION_TYPE.CANCEL]: '取消批次' }
export const EnableStatusLabel: Record<number, string> = { [ENABLE_STATUS.DISABLED]: '停用', [ENABLE_STATUS.ENABLED]: '启用' }
export const TransactionTypeLabel: Record<number, string> = { [TRANSACTION_TYPE.INCOME]: '收入', [TRANSACTION_TYPE.EXPENSE]: '支出', [TRANSACTION_TYPE.TRANSFER]: '转账', [TRANSACTION_TYPE.REFUND]: '退款', [TRANSACTION_TYPE.ADJUSTMENT]: '账户调整' }
export const TransactionSourceLabel: Record<number, string> = { [TRANSACTION_SOURCE.MANUAL]: '手工录入', [TRANSACTION_SOURCE.WECHAT]: '微信', [TRANSACTION_SOURCE.ALIPAY]: '支付宝', [TRANSACTION_SOURCE.PSBC]: '邮储银行', [TRANSACTION_SOURCE.CITIC_CREDIT]: '中信信用卡' }
export const AccountTypeLabel: Record<number, string> = { [ACCOUNT_TYPE.CASH]: '现金', [ACCOUNT_TYPE.BANK]: '银行卡', [ACCOUNT_TYPE.E_WALLET]: '电子钱包', [ACCOUNT_TYPE.OTHER]: '其他' }
export const CategoryTypeLabel: Record<number, string> = { [CATEGORY_TYPE.INCOME]: '收入分类', [CATEGORY_TYPE.EXPENSE]: '支出分类' }
export const EntryDirectionLabel: Record<number, string> = { [ENTRY_DIRECTION.IN]: '流入', [ENTRY_DIRECTION.OUT]: '流出' }
export const AdjustmentDirectionLabel: Record<number, string> = { [ADJUSTMENT_DIRECTION.INCREASE]: '增加', [ADJUSTMENT_DIRECTION.DECREASE]: '减少' }
export const BudgetScopeLabel: Record<number, string> = { [BUDGET_SCOPE.TOTAL]: '月度总预算', [BUDGET_SCOPE.CATEGORY]: '分类预算' }
export const BudgetStatusLabel: Record<number, string> = { [BUDGET_STATUS.NORMAL]: '正常', [BUDGET_STATUS.NEAR]: '接近预算', [BUDGET_STATUS.EXCEEDED]: '超出预算' }
export const ImportPlatformLabel: Record<number, string> = { [IMPORT_PLATFORM.WECHAT]: '微信', [IMPORT_PLATFORM.ALIPAY]: '支付宝', [IMPORT_PLATFORM.PSBC]: '邮储银行', [IMPORT_PLATFORM.CITIC_CREDIT]: '中信信用卡' }
export const ImportBatchStateLabel: Record<number, string> = { [IMPORT_BATCH_STATE.UPLOADING]: '上传中', [IMPORT_BATCH_STATE.PARSING]: '解析中', [IMPORT_BATCH_STATE.PREVIEW]: '待核对', [IMPORT_BATCH_STATE.COMMITTING]: '入账中', [IMPORT_BATCH_STATE.COMPLETED]: '完成', [IMPORT_BATCH_STATE.PARTIAL]: '部分成功', [IMPORT_BATCH_STATE.FAILED]: '失败', [IMPORT_BATCH_STATE.CANCELLED]: '已取消', [IMPORT_BATCH_STATE.EXPIRED]: '已过期' }
export const ImportValidationStateLabel: Record<number, string> = { [IMPORT_VALIDATION_STATE.READY]: '可处理', [IMPORT_VALIDATION_STATE.NEEDS_INPUT]: '待补充', [IMPORT_VALIDATION_STATE.DUPLICATE]: '已处理', [IMPORT_VALIDATION_STATE.INVALID]: '无效' }
export const ImportDecisionLabel: Record<number, string> = { [IMPORT_DECISION.IMPORT]: '新入账', [IMPORT_DECISION.LINK]: '关联已有记录', [IMPORT_DECISION.SKIP]: '跳过' }
export const ImportProcessingStateLabel: Record<number, string> = { [IMPORT_PROCESSING_STATE.PENDING]: '待处理', [IMPORT_PROCESSING_STATE.CREATED]: '已入账', [IMPORT_PROCESSING_STATE.LINKED]: '已关联', [IMPORT_PROCESSING_STATE.SKIPPED]: '已跳过', [IMPORT_PROCESSING_STATE.FAILED]: '失败' }
export const SourceEventKindLabel: Record<number, string> = { [SOURCE_EVENT_KIND.UNKNOWN]: '未识别', [SOURCE_EVENT_KIND.PAYMENT]: '支付', [SOURCE_EVENT_KIND.REFUND]: '退款', [SOURCE_EVENT_KIND.TRANSFER]: '转账' }
export const SourceTransactionStatusLabel: Record<number, string> = { [SOURCE_TRANSACTION_STATUS.UNKNOWN]: '未识别', [SOURCE_TRANSACTION_STATUS.SUCCEEDED]: '成功', [SOURCE_TRANSACTION_STATUS.REFUNDED]: '已退款', [SOURCE_TRANSACTION_STATUS.CLOSED]: '已关闭', [SOURCE_TRANSACTION_STATUS.FAILED]: '失败', [SOURCE_TRANSACTION_STATUS.PENDING]: '待确认', [SOURCE_TRANSACTION_STATUS.PARTIALLY_REFUNDED]: '部分退款' }
export const SourceRegistryStateLabel: Record<number, string> = { [SOURCE_REGISTRY_STATE.ACTIVE]: '有效', [SOURCE_REGISTRY_STATE.SOFT_DELETED]: '软删除', [SOURCE_REGISTRY_STATE.TOMBSTONE]: '墓碑' }
export const ImportOperationKindLabel: Record<number, string> = { [IMPORT_OPERATION_KIND.UPLOAD]: '上传', [IMPORT_OPERATION_KIND.CONFIRM]: '确认入账' }
export const ImportOperationStateLabel: Record<number, string> = { [IMPORT_OPERATION_STATE.QUEUED]: '排队', [IMPORT_OPERATION_STATE.RUNNING]: '执行中', [IMPORT_OPERATION_STATE.SUCCEEDED]: '成功', [IMPORT_OPERATION_STATE.PARTIAL]: '部分成功', [IMPORT_OPERATION_STATE.FAILED]: '失败' }
export const BatchItemOutcomeLabel: Record<number, string> = { [BATCH_ITEM_OUTCOME.SUCCEEDED]: '成功', [BATCH_ITEM_OUTCOME.FAILED]: '失败', [BATCH_ITEM_OUTCOME.UNPROCESSED]: '尚未处理' }
export const DuplicateReviewResolutionLabel: Record<number, string> = { [DUPLICATE_REVIEW_RESOLUTION.UNREVIEWED]: '未核对', [DUPLICATE_REVIEW_RESOLUTION.DISTINCT_CONFIRMED]: '核对为不同交易' }
export const PrivacyMigrationStateLabel: Record<number, string> = { [PRIVACY_MIGRATION_STATE.PREPARED]: '准备', [PRIVACY_MIGRATION_STATE.BACKFILLED]: '已回填', [PRIVACY_MIGRATION_STATE.SWITCHED]: '已切换', [PRIVACY_MIGRATION_STATE.CLEANUP_APPROVED]: '准许清理' }

/** 枚举名称到域与编码表的注册表，供契约测试使用。 */
export const ENUMS: Record<string, { domain: string; values: Record<string, number> }> = {
  UserStatus: { domain: 'system', values: USER_STATUS },
  LogResult: { domain: 'system', values: LOG_RESULT },
  PermissionType: { domain: 'system', values: PERMISSION_TYPE },
  TargetType: { domain: 'system', values: TARGET_TYPE },
  OperationType: { domain: 'system', values: OPERATION_TYPE },
  EnableStatus: { domain: 'finance', values: ENABLE_STATUS },
  TransactionType: { domain: 'finance', values: TRANSACTION_TYPE },
  TransactionSource: { domain: 'finance', values: TRANSACTION_SOURCE },
  AccountType: { domain: 'finance', values: ACCOUNT_TYPE },
  CategoryType: { domain: 'finance', values: CATEGORY_TYPE },
  EntryDirection: { domain: 'finance', values: ENTRY_DIRECTION },
  AdjustmentDirection: { domain: 'finance', values: ADJUSTMENT_DIRECTION },
  BudgetScope: { domain: 'finance', values: BUDGET_SCOPE },
  BudgetStatus: { domain: 'finance', values: BUDGET_STATUS },
  ImportPlatform: { domain: 'imports', values: IMPORT_PLATFORM },
  ImportBatchState: { domain: 'imports', values: IMPORT_BATCH_STATE },
  ImportValidationState: { domain: 'imports', values: IMPORT_VALIDATION_STATE },
  ImportDecision: { domain: 'imports', values: IMPORT_DECISION },
  ImportProcessingState: { domain: 'imports', values: IMPORT_PROCESSING_STATE },
  SourceEventKind: { domain: 'imports', values: SOURCE_EVENT_KIND },
  SourceTransactionStatus: { domain: 'imports', values: SOURCE_TRANSACTION_STATUS },
  SourceRegistryState: { domain: 'imports', values: SOURCE_REGISTRY_STATE },
  ImportOperationKind: { domain: 'imports', values: IMPORT_OPERATION_KIND },
  ImportOperationState: { domain: 'imports', values: IMPORT_OPERATION_STATE },
  BatchItemOutcome: { domain: 'imports', values: BATCH_ITEM_OUTCOME },
  DuplicateReviewResolution: { domain: 'imports', values: DUPLICATE_REVIEW_RESOLUTION },
  PrivacyMigrationState: { domain: 'privacy', values: PRIVACY_MIGRATION_STATE },
}
