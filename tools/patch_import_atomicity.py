from pathlib import Path
p = Path('backend/src/main/java/com/muqiu/managentcenter/finance/imports/ImportConfirmWorker.java')
s = p.read_text(encoding='utf-8')
s = s.replace('    /** JSON。 */', '    /** 单条原子事务边界。 */\n    private final ImportPostingTransaction postingTransaction;\n    /** JSON。 */')
s = s.replace('            FinanceTransactionRepository transactionRepository) {', '            FinanceTransactionRepository transactionRepository, ImportPostingTransaction postingTransaction) {')
s = s.replace('        this.transactionRepository = transactionRepository;', '        this.transactionRepository = transactionRepository;\n        this.postingTransaction = postingTransaction;')
s = s.replace('                process(book, batch.platform(), batchId, operationId, selected);', '''                long itemId = Long.parseLong(selected.get("itemId"));
                try {
                    postingTransaction.execute(() -> {
                        repository.lockPosting(bookId, batchId, itemId);
                        process(book, batch.platform(), batchId, operationId, selected);
                    });
                } catch (DuplicateKeyException duplicate) {
                    repository.markProcessed(bookId, itemId, operationId, 4, null,
                            ErrorCode.SOURCE_ALREADY_PROCESSED.code());
                } catch (ApiException failure) {
                    repository.markProcessed(bookId, itemId, operationId, 4, null, failure.error().code());
                }''')
s = s.replace('''            } catch (DuplicateKeyException alreadyLinked) {
                repository.markProcessed(book.id(), itemId, operationId, 4, null, ErrorCode.SOURCE_ALREADY_PROCESSED.code());
            }''', '''            } catch (DuplicateKeyException alreadyLinked) {
                throw alreadyLinked;
            }''')
s = s.replace('''        } catch (DuplicateKeyException alreadyReserved) {
            repository.markProcessed(book.id(), itemId, operationId, 4, null, ErrorCode.SOURCE_ALREADY_PROCESSED.code());
        } catch (ApiException failure) {
            if (registryId != null) repository.releaseSource(book.id(), registryId);
            repository.markProcessed(book.id(), itemId, operationId, 4, null, failure.error().code());
        }''', '''        } catch (RuntimeException failure) {
            // 不在事务内吞异常或删除占位：整个单条事务必须一起回滚。
            throw failure;
        }''')
p.write_text(s, encoding='utf-8')
