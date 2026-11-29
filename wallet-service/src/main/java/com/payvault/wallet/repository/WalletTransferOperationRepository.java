package com.payvault.wallet.repository;

import com.payvault.wallet.entity.WalletTransferOperation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletTransferOperationRepository
        extends JpaRepository<WalletTransferOperation, String> {
}
