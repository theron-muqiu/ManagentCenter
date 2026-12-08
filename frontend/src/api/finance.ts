import { getToken, request } from './http'
import type { Page } from './types'

/** 交易类型编码：0 收入、1 支出、2 转账、3 退款、4 账户调整。 */
export interface Transaction {
  id: string
  transactionNo: string
  type: number
  amount: string
  categoryId: string | null
  categoryName: string | null
  parentCategoryId: string | null
  parentCategoryName: string | null
  fromAccountId: string | null
  fromAccountName: string | null
  toAccountId: string | null
  toAccountName: string | null
  channelId: string | null
  channelName: string | null
  relatedTransactionId: string | null
  occurredAt: string
  merchant: string | null
  remark: string | null
  source: number
  version: string
  negativeBalanceWarning?: boolean | null
}

/** 账户流水明细。 */
export interface TransactionEntry { id: string; accountId: string; accountName: string; direction: number; amount: string }

/** 交易详情。 */
export interface TransactionDetail extends Transaction {
  entries: TransactionEntry[]
  refundedAmount: string
  refundableAmount: string
}

/** 账户。 */
export interface Account {
  id: string
  name: string
  accountType: number
  openingBalance: string
  openingBalanceAt: string
  currentBalance: string
  icon: string | null
  color: string | null
  sortOrder: number
  remark: string | null
  status: number
  version: string
}

/** 账户详情与金额构成。 */
export interface AccountDetail extends Account {
  incomeTotal: string
  expenseTotal: string
  transferInTotal: string
  transferOutTotal: string
  refundTotal: string
  adjustmentInTotal: string
  adjustmentOutTotal: string
}

/** 账户流水条目。 */
export interface AccountEntry {
  transactionId: string
  transactionNo: string
  type: number
  occurredAt: string
  direction: number
  amount: string
  categoryName: string | null
  accountName: string
  remark: string | null
}

/** 分类节点。 */
export interface CategoryNode {
  id: string
  type: number
  parentId: string
  name: string
  icon: string | null
  color: string | null
  sortOrder: number
  isSystem: number
  status: number
  version: string
  children: CategoryNode[]
}

/** 月度收支汇总。 */
export interface MonthSummary {
  month: string
  income: string
  expense: string
  refund: string
  netExpense: string
  balance: string
  savingsRate: string | null
  transactionCount: number
}

/** 分类统计行。 */
export interface CategoryStat { categoryId: string; categoryName: string; amount: string; ratio: string }

/** 分类统计结果。 */
export interface CategoryStatResult { month: string; type: number; total: string; items: CategoryStat[] }

/** 趋势点位。 */
export interface TrendPoint { period: string; income: string; expense: string; refund: string; balance: string }

/** 收支趋势。 */
export interface Trend { granularity: string; points: TrendPoint[] }

/** 预算进度项。 */
export interface BudgetProgressItem {
  scope: number
  categoryId: string
  categoryName: string | null
  budgetAmount: string
  usedAmount: string
  usageRate: string
  status: number
}

/** 预算进度。 */
export interface BudgetProgress { month: string; configured: boolean; total: BudgetProgressItem | null; categories: BudgetProgressItem[] }

/** 月度预算配置。 */
export interface Budget {
  month: string
  configured: boolean
  totalAmount: string | null
  categoryBudgets: { categoryId: string; categoryName: string | null; amount: string }[]
  overTotalBudget: boolean | null
}

/** 历史预算概要。 */
export interface BudgetMonthSummary { month: string; totalAmount: string; usedAmount: string; usageRate: string; status: number }

/** 账户分析。 */
export interface AccountAnalysis {
  accountId: string
  accountName: string
  accountType: number
  currentBalance: string
  income: string
  expense: string
  refund: string
  transferIn: string
  transferOut: string
  adjustmentIn: string
  adjustmentOut: string
}

/** 年度报告。 */
export interface YearlyReport {
  year: number
  income: string
  expense: string
  refund: string
  balance: string
  months: TrendPoint[]
  maxExpense: { transactionId: string; amount: string; occurredAt: string; categoryName: string | null } | null
  maxExpenseMonth: string | null
  categoryRanking: CategoryStat[]
}

/** 财务总览。 */
export interface Dashboard {
  month: string
  summary: MonthSummary
  totalAssets: string
  accounts: Account[]
  categoryRanking: CategoryStat[]
  budget: BudgetProgress
  recentTransactions: Transaction[]
}

/** 回收站条目。 */
export interface RecycleBinItem {
  id: string
  transactionNo: string
  type: number
  amount: string
  categoryName: string | null
  accountName: string | null
  occurredAt: string
  deletedAt: string
  remainingDays: number
}

/** 当前账本。 */
export interface Book { id: string; name: string; currencyCode: string; timezone: string }

const base = '/finance'

/** 获取或初始化当前账本。 */
export function fetchBook() { return request<Book>(`${base}/book`) }

/** 查询交易分页。 */
export function fetchTransactions(params: Record<string, string | number | undefined>) {
  return request<Page<Transaction>>(`${base}/transactions${query(params)}`)
}

/** 显式检索：关键字放请求体，由服务端解密匹配后返回精确分页。 */
export function searchTransactions(body: {
  month?: string; from?: string; to?: string; type?: number; categoryId?: string;
  accountId?: string; channelId?: string; keyword?: string; page: number; size: number
}) {
  return request<Page<Transaction>>(`${base}/transactions/query`, 'POST', body)
}

/** 查询交易详情。 */
export function fetchTransaction(id: string) { return request<TransactionDetail>(`${base}/transactions/${id}`) }

/** 新增收入或支出。 */
export function createTransaction(body: Record<string, unknown>) {
  return request<Transaction>(`${base}/transactions`, 'POST', body)
}

/** 新增转账。 */
export function createTransfer(body: Record<string, unknown>) {
  return request<Transaction>(`${base}/transfers`, 'POST', body)
}

/** 新增退款。 */
export function createRefund(id: string, body: Record<string, unknown>) {
  return request<Transaction>(`${base}/transactions/${id}/refunds`, 'POST', body)
}

/** 修改交易。 */
export function updateTransaction(id: string, body: Record<string, unknown>) {
  return request<Transaction>(`${base}/transactions/${id}`, 'PUT', body)
}

/** 删除交易。 */
export function deleteTransaction(id: string, version: string) {
  return request<null>(`${base}/transactions/${id}?version=${encodeURIComponent(version)}`, 'DELETE')
}

/** 查询月度收支汇总。 */
export function fetchSummary(params: Record<string, string | undefined>) {
  return request<MonthSummary>(`${base}/summary${query(params)}`)
}

/** 查询回收站。 */
export function fetchRecycleBin(page: number, size: number) {
  return request<Page<RecycleBinItem>>(`${base}/recycle-bin?page=${page}&size=${size}`)
}

/** 恢复交易。 */
export function restoreTransaction(id: string) {
  return request<Transaction>(`${base}/recycle-bin/${id}/restore`, 'POST')
}

/** 查询账户列表。 */
export function fetchAccounts(status?: number) {
  return request<Account[]>(`${base}/accounts${status === undefined ? '' : `?status=${status}`}`)
}

/** 新增账户。 */
export function createAccount(body: Record<string, unknown>) { return request<Account>(`${base}/accounts`, 'POST', body) }

/** 查询账户详情。 */
export function fetchAccount(id: string) { return request<AccountDetail>(`${base}/accounts/${id}`) }

/** 修改账户。 */
export function updateAccount(id: string, body: Record<string, unknown>) {
  return request<Account>(`${base}/accounts/${id}`, 'PUT', body)
}

/** 调整账户状态。 */
export function changeAccountStatus(id: string, body: Record<string, unknown>) {
  return request<Account>(`${base}/accounts/${id}/status`, 'PUT', body)
}

/** 删除账户。 */
export function deleteAccount(id: string, version: string) {
  return request<null>(`${base}/accounts/${id}?version=${encodeURIComponent(version)}`, 'DELETE')
}

/** 查询账户流水。 */
export function fetchAccountEntries(id: string, page: number, size: number) {
  return request<Page<AccountEntry>>(`${base}/accounts/${id}/entries?page=${page}&size=${size}`)
}

/** 新增账户调整。 */
export function createAdjustment(id: string, body: Record<string, unknown>) {
  return request<Transaction>(`${base}/accounts/${id}/adjustments`, 'POST', body)
}

/** 查询分类树。 */
export function fetchCategories(type?: number, status?: number) {
  return request<CategoryNode[]>(`${base}/categories${query({ type, status })}`)
}

/** 新增分类。 */
export function createCategory(body: Record<string, unknown>) {
  return request<CategoryNode>(`${base}/categories`, 'POST', body)
}

/** 修改分类。 */
export function updateCategory(id: string, body: Record<string, unknown>) {
  return request<CategoryNode>(`${base}/categories/${id}`, 'PUT', body)
}

/** 调整分类状态。 */
export function changeCategoryStatus(id: string, body: Record<string, unknown>) {
  return request<CategoryNode>(`${base}/categories/${id}/status`, 'PUT', body)
}

/** 删除分类。 */
export function deleteCategory(id: string, version: string) {
  return request<null>(`${base}/categories/${id}?version=${encodeURIComponent(version)}`, 'DELETE')
}

/** 分类排序。 */
export function sortCategories(body: Record<string, unknown>) {
  return request<CategoryNode[]>(`${base}/categories/sort`, 'POST', body)
}

/** 查询月度预算。 */
export function fetchBudget(month: string) { return request<Budget>(`${base}/budgets/${month}`) }

/** 保存月度预算。 */
export function saveBudget(month: string, body: Record<string, unknown>) {
  return request<Budget>(`${base}/budgets/${month}`, 'PUT', body)
}

/** 查询预算进度。 */
export function fetchBudgetProgress(month: string) {
  return request<BudgetProgress>(`${base}/budgets/${month}/progress`)
}

/** 查询历史预算。 */
export function fetchBudgetHistory(page: number, size: number) {
  return request<Page<BudgetMonthSummary>>(`${base}/budgets?page=${page}&size=${size}`)
}

/** 查询财务总览。 */
export function fetchDashboard(month?: string) { return request<Dashboard>(`${base}/dashboard${query({ month })}`) }

/** 查询收支趋势。 */
export function fetchTrend(from: string, to: string, granularity: string) {
  return request<Trend>(`${base}/reports/trend${query({ from, to, granularity })}`)
}

/** 查询分类统计。 */
export function fetchCategoryStats(month: string, type: number) {
  return request<CategoryStatResult>(`${base}/reports/categories${query({ month, type })}`)
}

/** 查询账户分析。 */
export function fetchAccountAnalysis(from?: string, to?: string) {
  return request<AccountAnalysis[]>(`${base}/reports/accounts${query({ from, to })}`)
}

/** 查询年度报告。 */
export function fetchYearly(year: number) { return request<YearlyReport>(`${base}/reports/yearly?year=${year}`) }

/** 导出月度财务汇总 CSV。 */
export function downloadMonthlySummary(month: string) {
  return download(`${base}/exports/monthly-summary?month=${encodeURIComponent(month)}`, `finance-monthly-summary-${month}.csv`)
}

/** 导出按月收支趋势 CSV。 */
export function downloadMonthlyTrend(from: string, to: string) {
  return download(`${base}/exports/monthly-trend?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`,
    `finance-monthly-trend-${from}-${to}.csv`)
}

/** 拼接查询参数，忽略空值。 */
function query(params: Record<string, string | number | undefined>) {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== '') search.set(key, String(value))
  }
  const text = search.toString()
  return text ? `?${text}` : ''
}

/** 下载 CSV，失败时转为统一错误提示。 */
async function download(path: string, fileName: string) {
  const token = getToken()
  const response = await fetch('/api' + path, {
    method: 'GET',
    credentials: 'omit',
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  if (!response.ok) {
    const data = await response.json().catch(() => ({ message: '导出失败' }))
    throw new Error(data.message || '导出失败')
  }
  const blob = await response.blob()
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  link.click()
  URL.revokeObjectURL(url)
}

/** 支付渠道。 */
export interface Channel {
  id: string
  name: string
  icon: string | null
  color: string | null
  sortOrder: number
  isSystem: boolean
  status: number
  version: string
}

/** 统计面板钱包走马灯卡片。 */
export interface WalletStat {
  id: string
  name: string
  accountType: number
  icon: string | null
  color: string | null
  balance: string
  periodIncome: string
  periodExpense: string
  periodTransferIn: string
  periodTransferOut: string
}

/** 统计面板折线图数据点。 */
export interface TrendSeriesPoint {
  bucket: string
  label: string
  expense: string
  income: string
  net: string
}

/** 支出分类分布数据点。 */
export interface CategoryShareStat {
  categoryId: string
  categoryName: string
  parentCategoryName: string | null
  amount: string
  ratio: string
  count: number
}

/** 统计面板统一聚合响应。 */
export interface StatsPanel {
  from: string
  to: string
  granularity: 'DAY' | 'WEEK' | 'MONTH' | 'YEAR'
  totalBalance: string
  periodExpense: string
  periodIncome: string
  periodNet: string
  wallets: WalletStat[]
  trend: TrendSeriesPoint[]
  expenseTop10Categories: CategoryShareStat[]
  expenseCategoryPie: CategoryShareStat[]
  top10Expenses: Transaction[]
}

/** 查询支付渠道列表。 */
export function fetchChannels(status?: number) {
  return request<Channel[]>(`${base}/channels${status === undefined ? '' : `?status=${status}`}`)
}

/** 新增支付渠道。 */
export function createChannel(body: Record<string, unknown>) {
  return request<Channel>(`${base}/channels`, 'POST', body)
}

/** 修改支付渠道。 */
export function updateChannel(id: string, body: Record<string, unknown>) {
  return request<Channel>(`${base}/channels/${id}`, 'PUT', body)
}

/** 启用或停用支付渠道。 */
export function changeChannelStatus(id: string, body: Record<string, unknown>) {
  return request<Channel>(`${base}/channels/${id}/status`, 'PUT', body)
}

/** 查询新版统计面板数据。 */
export function fetchStatsPanel(params: {
  from?: string
  to?: string
  granularity?: 'DAY' | 'WEEK' | 'MONTH' | 'YEAR'
  categoryLevel?: 'PARENT' | 'LEAF'
}) {
  return request<StatsPanel>(`${base}/stats/panel${query(params)}`)
}

/** 交易类型文案。 */
export const transactionTypeLabel: Record<number, string> = { 0: '收入', 1: '支出', 2: '转账（不计收支）', 3: '退款', 4: '余额校准' }
/** 账户类型文案。 */
export const accountTypeLabel: Record<number, string> = { 0: '现金', 1: '银行卡', 2: '电子钱包', 3: '其他' }
/** 预算状态文案。 */
export const budgetStatusLabel: Record<number, string> = { 0: '正常', 1: '接近预算', 2: '超出预算' }
