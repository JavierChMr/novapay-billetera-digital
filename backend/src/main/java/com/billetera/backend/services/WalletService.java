package com.billetera.backend.services;

import com.billetera.backend.dtos.DepositRequest;
import com.billetera.backend.dtos.RecipientLookupResponse;
import com.billetera.backend.dtos.TransactionResponse;
import com.billetera.backend.dtos.TransferRequest;
import com.billetera.backend.dtos.WalletSummaryResponse;
import com.billetera.backend.models.Transaction;
import com.billetera.backend.models.TransactionStatus;
import com.billetera.backend.models.TransactionType;
import com.billetera.backend.models.User;
import com.billetera.backend.models.Wallet;
import com.billetera.backend.repositories.TransactionRepository;
import com.billetera.backend.repositories.WalletRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WalletService {

    private static final BigDecimal MAX_TRANSFER_AMOUNT = new BigDecimal("2000.00");
    private static final BigDecimal MAX_DEPOSIT_AMOUNT = new BigDecimal("10000.00");
    private static final BigDecimal MIN_TRANSFER_AMOUNT = new BigDecimal("0.10");
    private static final BigDecimal MIN_DEPOSIT_AMOUNT = new BigDecimal("1.00");
    private static final DateTimeFormatter OP_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final String OP_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final PasswordEncoder passwordEncoder;
    private final PinSecurityService pinSecurityService;

    @Transactional(readOnly = true)
    public WalletSummaryResponse getMyWallet(UUID userId) {
        Wallet wallet = walletRepository.findByUserIdWithUser(userId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Billetera no encontrada."));

        User user = wallet.getUser();
        var sec = pinSecurityService.toSettingsResponse(user, null);
        return new WalletSummaryResponse(
                wallet.getId(),
                wallet.getAccountNumber(),
                wallet.getBalance(),
                wallet.getCurrency(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                sec.transfersFrozen(),
                sec.failedPinAttempts(),
                sec.pinLocked(),
                sec.pinLockedUntil(),
                sec.remainingLockSeconds()
        );
    }

    @Transactional(readOnly = true)
    public List<RecipientLookupResponse> getRecentContacts(UUID userId) {
        Wallet wallet = walletRepository.findByUserIdWithUser(userId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Billetera no encontrada."));

        List<Transaction> outgoing = transactionRepository.findCompletedOutgoingTransfersByWalletId(wallet.getId());
        Map<UUID, RecipientLookupResponse> uniqueContacts = new LinkedHashMap<>();

        for (Transaction tx : outgoing) {
            Wallet receiver = tx.getReceiverWallet();
            if (receiver != null && !uniqueContacts.containsKey(receiver.getId())) {
                User receiverUser = receiver.getUser();
                uniqueContacts.put(
                        receiver.getId(),
                        new RecipientLookupResponse(
                                receiverUser.getFullName(),
                                receiver.getAccountNumber(),
                                receiverUser.getPhone()
                        )
                );
                if (uniqueContacts.size() == 5) {
                    break;
                }
            }
        }

        return List.copyOf(uniqueContacts.values());
    }

    @Transactional(readOnly = true)
    public RecipientLookupResponse lookupRecipient(UUID currentUserId, String rawIdentifier) {
        String identifier = normalizeIdentifier(rawIdentifier);
        if (identifier.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Ingresa un número de celular o cuenta válido.");
        }

        Wallet targetWallet = walletRepository.findByAccountNumberOrUserPhone(identifier)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "No encontramos ninguna cuenta NovaPay con ese celular o número de cuenta."
                ));

        if (targetWallet.getUser().getId().equals(currentUserId)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "No puedes transferir dinero a tu propia cuenta.");
        }

        return new RecipientLookupResponse(
                targetWallet.getUser().getFullName(),
                targetWallet.getAccountNumber(),
                targetWallet.getUser().getPhone()
        );
    }

    @Transactional
    public TransactionResponse deposit(UUID userId, DepositRequest request) {
        UUID idempotencyKey = request.idempotencyKey() != null ? request.idempotencyKey() : UUID.randomUUID();

        Optional<Transaction> existingTx = transactionRepository.findByIdempotencyKeyWithDetails(idempotencyKey);
        if (existingTx.isPresent()) {
            Transaction tx = existingTx.get();
            if (!tx.getReceiverWallet().getUser().getId().equals(userId)) {
                throw new BusinessException(HttpStatus.CONFLICT, "La clave de operación ya fue utilizada.");
            }
            return toResponse(tx, tx.getReceiverWallet().getId(), tx.getReceiverWallet().getBalance());
        }

        BigDecimal amount = normalizeAmount(request.amount());
        if (amount.compareTo(MIN_DEPOSIT_AMOUNT) < 0 || amount.compareTo(MAX_DEPOSIT_AMOUNT) > 0) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "El monto de recarga debe estar entre S/ 1.00 y S/ 10,000.00."
            );
        }

        Wallet wallet = walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Billetera no encontrada."));

        wallet.setBalance(wallet.getBalance().add(amount).setScale(2, RoundingMode.HALF_UP));
        walletRepository.save(wallet);

        String concept = (request.concept() == null || request.concept().trim().isEmpty())
                ? "Recarga de saldo"
                : request.concept().trim();

        Transaction transaction = Transaction.builder()
                .operationCode(generateOperationCode())
                .idempotencyKey(idempotencyKey)
                .type(TransactionType.DEPOSIT)
                .status(TransactionStatus.COMPLETED)
                .amount(amount)
                .concept(concept)
                .senderWallet(null)
                .receiverWallet(wallet)
                .createdAt(LocalDateTime.now())
                .build();

        Transaction saved = transactionRepository.save(transaction);
        return toResponse(saved, wallet.getId(), wallet.getBalance());
    }

    @Transactional
    public TransactionResponse transfer(UUID senderUserId, TransferRequest request) {
        Optional<Transaction> existingTx = transactionRepository.findByIdempotencyKeyWithDetails(request.idempotencyKey());
        if (existingTx.isPresent()) {
            Transaction tx = existingTx.get();
            if (tx.getSenderWallet() == null || !tx.getSenderWallet().getUser().getId().equals(senderUserId)) {
                throw new BusinessException(HttpStatus.CONFLICT, "La clave de idempotencia ya fue utilizada.");
            }
            return toResponse(tx, tx.getSenderWallet().getId(), tx.getSenderWallet().getBalance());
        }

        BigDecimal amount = normalizeAmount(request.amount());
        if (amount.compareTo(MIN_TRANSFER_AMOUNT) < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "El monto mínimo de transferencia es S/ 0.10.");
        }
        if (amount.compareTo(MAX_TRANSFER_AMOUNT) > 0) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "El límite máximo por transferencia es de S/ 2,000.00."
            );
        }

        String recipientIdentifier = normalizeIdentifier(request.recipientIdentifier());
        Wallet senderRef = walletRepository.findByUserIdWithUser(senderUserId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Tu billetera no fue encontrada."));
        Wallet receiverRef = walletRepository.findByAccountNumberOrUserPhone(recipientIdentifier)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "El destinatario no existe en NovaPay."
                ));

        if (senderRef.getId().equals(receiverRef.getId())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "No puedes transferir dinero a tu propia cuenta.");
        }

        // Adquirir bloqueos pesimistas en orden determinista por UUID para prevenir deadlocks.
        Wallet senderWallet;
        Wallet receiverWallet;
        if (senderRef.getId().compareTo(receiverRef.getId()) < 0) {
            senderWallet = lockWallet(senderRef.getId());
            receiverWallet = lockWallet(receiverRef.getId());
        } else {
            receiverWallet = lockWallet(receiverRef.getId());
            senderWallet = lockWallet(senderRef.getId());
        }

        User senderUser = senderWallet.getUser();

        if (senderUser.isTransfersFrozen()) {
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "Tus envíos salientes están congelados. Desactiva el congelamiento en Seguridad para transferir."
            );
        }

        pinSecurityService.ensurePinNotLocked(senderUser);

        if (!passwordEncoder.matches(request.pin(), senderUser.getPinHash())) {
            PinSecurityService.PinFailureResult failure = pinSecurityService.recordFailedPinAttempt(senderUser.getId());
            if (failure.locked()) {
                throw new BusinessException(
                        HttpStatus.LOCKED,
                        "PIN transaccional incorrecto. Alcanzaste 3 intentos fallidos; tus transferencias quedaron bloqueadas por 15 minutos."
                );
            }
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "PIN transaccional incorrecto. Te quedan " + failure.remainingAttempts()
                            + (failure.remainingAttempts() == 1 ? " intento " : " intentos ")
                            + "antes del bloqueo temporal de 15 minutos."
            );
        }

        if (senderUser.getFailedPinAttempts() > 0 || senderUser.getPinLockedUntil() != null) {
            senderUser.setFailedPinAttempts(0);
            senderUser.setPinLockedUntil(null);
        }

        if (senderWallet.getBalance().compareTo(amount) < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Saldo insuficiente para realizar esta transferencia.");
        }

        senderWallet.setBalance(senderWallet.getBalance().subtract(amount).setScale(2, RoundingMode.HALF_UP));
        receiverWallet.setBalance(receiverWallet.getBalance().add(amount).setScale(2, RoundingMode.HALF_UP));

        walletRepository.save(senderWallet);
        walletRepository.save(receiverWallet);

        String concept = (request.concept() == null || request.concept().trim().isEmpty())
                ? "Transferencia NovaPay"
                : request.concept().trim();

        Transaction transaction = Transaction.builder()
                .operationCode(generateOperationCode())
                .idempotencyKey(request.idempotencyKey())
                .type(TransactionType.TRANSFER)
                .status(TransactionStatus.COMPLETED)
                .amount(amount)
                .concept(concept)
                .senderWallet(senderWallet)
                .receiverWallet(receiverWallet)
                .createdAt(LocalDateTime.now())
                .build();

        Transaction saved = transactionRepository.save(transaction);
        return toResponse(saved, senderWallet.getId(), senderWallet.getBalance());
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> getTransactions(UUID userId, String rawFilter) {
        Wallet wallet = walletRepository.findByUserIdWithUser(userId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Billetera no encontrada."));

        String filter = rawFilter == null ? "ALL" : rawFilter.trim().toUpperCase(Locale.ROOT);
        List<Transaction> transactions = switch (filter) {
            case "INCOME", "INGRESOS" -> transactionRepository.findIncomesByWalletIdOrderByCreatedAtDesc(wallet.getId());
            case "EXPENSE", "ENVIOS" -> transactionRepository.findExpensesByWalletIdOrderByCreatedAtDesc(wallet.getId());
            default -> transactionRepository.findAllByWalletIdOrderByCreatedAtDesc(wallet.getId());
        };

        return transactions.stream()
                .map(tx -> toResponse(tx, wallet.getId(), null))
                .toList();
    }

    private Wallet lockWallet(UUID walletId) {
        return walletRepository.findByIdForUpdate(walletId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Billetera no encontrada durante la operación."));
    }

    private TransactionResponse toResponse(Transaction tx, UUID viewerWalletId, BigDecimal resultingBalance) {
        Wallet senderWallet = tx.getSenderWallet();
        Wallet receiverWallet = tx.getReceiverWallet();

        boolean isDeposit = tx.getType() == TransactionType.DEPOSIT;
        boolean isExpense = senderWallet != null && senderWallet.getId().equals(viewerWalletId);
        String direction = isExpense ? "EXPENSE" : "INCOME";

        String senderName = senderWallet != null ? senderWallet.getUser().getFullName() : "Recarga NovaPay";
        String senderAccount = senderWallet != null ? senderWallet.getAccountNumber() : "DEPOSITO";
        String receiverName = receiverWallet.getUser().getFullName();
        String receiverAccount = receiverWallet.getAccountNumber();

        String counterpartyName;
        String counterpartyAccount;
        String counterpartyPhone;

        if (isDeposit) {
            counterpartyName = "Recarga a tu billetera";
            counterpartyAccount = receiverWallet.getAccountNumber();
            counterpartyPhone = receiverWallet.getUser().getPhone();
        } else if (isExpense) {
            counterpartyName = receiverName;
            counterpartyAccount = receiverAccount;
            counterpartyPhone = receiverWallet.getUser().getPhone();
        } else {
            counterpartyName = senderName;
            counterpartyAccount = senderAccount;
            counterpartyPhone = senderWallet != null ? senderWallet.getUser().getPhone() : "";
        }

        return new TransactionResponse(
                tx.getId(),
                tx.getOperationCode(),
                tx.getIdempotencyKey(),
                tx.getType().name(),
                direction,
                tx.getStatus().name(),
                tx.getAmount(),
                receiverWallet.getCurrency(),
                tx.getConcept(),
                counterpartyName,
                counterpartyAccount,
                counterpartyPhone,
                senderName,
                senderAccount,
                receiverName,
                receiverAccount,
                tx.getCreatedAt(),
                resultingBalance
        );
    }

    private BigDecimal normalizeAmount(BigDecimal value) {
        if (value == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "El monto es obligatorio.");
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private String normalizeIdentifier(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replaceAll("[\\s-]+", "").trim();
    }

    private String generateOperationCode() {
        String datePart = LocalDateTime.now().format(OP_DATE_FORMAT);
        StringBuilder randomPart = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            randomPart.append(OP_CHARS.charAt(SECURE_RANDOM.nextInt(OP_CHARS.length())));
        }
        return "NP-" + datePart + "-" + randomPart;
    }
}
