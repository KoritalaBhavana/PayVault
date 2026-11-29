package com.payvault.wallet.service;

import com.payvault.wallet.dto.InternalTransferRequest;
import com.payvault.wallet.dto.InternalTransferResponse;
import com.payvault.wallet.entity.WalletTransferOperation;
import com.payvault.wallet.exception.IdempotencyConflictException;
import com.payvault.wallet.exception.TransferOperationNotFoundException;
import com.payvault.wallet.repository.WalletTransferOperationRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class WalletTransferService {

    private final WalletTransferExecutor executor;
    private final WalletTransferOperationRepository operationRepository;

    public WalletTransferService(
            WalletTransferExecutor executor,
            WalletTransferOperationRepository operationRepository) {
        this.executor = executor;
        this.operationRepository = operationRepository;
    }

    public InternalTransferResponse transfer(
            String idempotencyKey,
            InternalTransferRequest request) {
        try {
            return executor.execute(idempotencyKey, request);
        } catch (DataIntegrityViolationException exception) {
            WalletTransferOperation operation = operationRepository
                    .findById(idempotencyKey)
                    .orElseThrow(() -> exception);
            if (!operation.getSenderUserId().equals(request.senderUserId())
                    || !operation.getReceiverUserId().equals(request.receiverUserId())
                    || operation.getAmount().compareTo(request.amount()) != 0) {
                throw new IdempotencyConflictException();
            }
            return new InternalTransferResponse(
                    operation.getIdempotencyKey(),
                    operation.getSenderUserId(),
                    operation.getReceiverUserId(),
                    operation.getAmount(),
                    operation.getStatus(),
                    operation.getSenderBalance(),
                    operation.getReceiverBalance(),
                    operation.getErrorCode(),
                    operation.getErrorMessage());
        }
    }

    public InternalTransferResponse getResult(String idempotencyKey) {
        WalletTransferOperation operation = operationRepository.findById(idempotencyKey)
                .orElseThrow(() -> new TransferOperationNotFoundException(idempotencyKey));
        return new InternalTransferResponse(
                operation.getIdempotencyKey(),
                operation.getSenderUserId(),
                operation.getReceiverUserId(),
                operation.getAmount(),
                operation.getStatus(),
                operation.getSenderBalance(),
                operation.getReceiverBalance(),
                operation.getErrorCode(),
                operation.getErrorMessage());
    }
}
