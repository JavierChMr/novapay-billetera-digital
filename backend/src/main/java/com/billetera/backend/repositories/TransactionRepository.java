package com.billetera.backend.repositories;

import com.billetera.backend.models.Transaction;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    @Query("""
            SELECT t FROM Transaction t
            LEFT JOIN FETCH t.senderWallet sw
            LEFT JOIN FETCH sw.user
            JOIN FETCH t.receiverWallet rw
            JOIN FETCH rw.user
            WHERE t.idempotencyKey = :idempotencyKey
            """)
    Optional<Transaction> findByIdempotencyKeyWithDetails(@Param("idempotencyKey") UUID idempotencyKey);

    @Query("""
            SELECT t FROM Transaction t
            LEFT JOIN FETCH t.senderWallet sw
            LEFT JOIN FETCH sw.user
            JOIN FETCH t.receiverWallet rw
            JOIN FETCH rw.user
            WHERE sw.id = :walletId OR rw.id = :walletId
            ORDER BY t.createdAt DESC
            """)
    List<Transaction> findAllByWalletIdOrderByCreatedAtDesc(@Param("walletId") UUID walletId);

    @Query("""
            SELECT t FROM Transaction t
            LEFT JOIN FETCH t.senderWallet sw
            LEFT JOIN FETCH sw.user
            JOIN FETCH t.receiverWallet rw
            JOIN FETCH rw.user
            WHERE rw.id = :walletId
            ORDER BY t.createdAt DESC
            """)
    List<Transaction> findIncomesByWalletIdOrderByCreatedAtDesc(@Param("walletId") UUID walletId);

    @Query("""
            SELECT t FROM Transaction t
            JOIN FETCH t.senderWallet sw
            JOIN FETCH sw.user
            JOIN FETCH t.receiverWallet rw
            JOIN FETCH rw.user
            WHERE sw.id = :walletId
            ORDER BY t.createdAt DESC
            """)
    List<Transaction> findExpensesByWalletIdOrderByCreatedAtDesc(@Param("walletId") UUID walletId);

    @Query("""
            SELECT t FROM Transaction t
            JOIN FETCH t.receiverWallet rw
            JOIN FETCH rw.user
            WHERE t.senderWallet.id = :walletId
              AND t.type = com.billetera.backend.models.TransactionType.TRANSFER
              AND t.status = com.billetera.backend.models.TransactionStatus.COMPLETED
            ORDER BY t.createdAt DESC
            """)
    List<Transaction> findCompletedOutgoingTransfersByWalletId(@Param("walletId") UUID walletId);
}
