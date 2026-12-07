import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import * as QRCode from 'qrcode';
import { AuthService } from '../../core/services/auth.service';
import { WalletService } from '../../core/services/wallet.service';
import {
  ApiErrorResponse,
  RecipientLookup,
  SecuritySettingsResponse,
  TransactionFilter,
  TransactionItem,
  WalletSummary,
} from '../../core/models/wallet.models';
import { downloadReceiptPng } from '../../core/utils/receipt-exporter';

type ActiveModal = 'none' | 'deposit' | 'transfer' | 'qr' | 'detail' | 'security';
type TransferStep = 1 | 2 | 3;

@Component({
  selector: 'app-dashboard',
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css',
})
export class DashboardComponent implements OnInit {
  private readonly authService = inject(AuthService);
  private readonly walletService = inject(WalletService);
  private readonly fb = inject(FormBuilder);

  readonly wallet = signal<WalletSummary | null>(null);
  readonly transactions = signal<TransactionItem[]>([]);
  readonly activeFilter = signal<TransactionFilter>('ALL');
  readonly searchQuery = signal('');

  readonly loadingWallet = signal(true);
  readonly loadingTransactions = signal(true);
  readonly dashboardError = signal<string | null>(null);

  readonly hideBalance = signal(false);
  readonly copiedAccount = signal(false);
  readonly copiedCode = signal(false);

  readonly activeModal = signal<ActiveModal>('none');
  readonly selectedTransaction = signal<TransactionItem | null>(null);

  // Recent contacts
  readonly recentContacts = signal<RecipientLookup[]>([]);
  readonly loadingContacts = signal(false);

  // Security & Profile modal state
  readonly freezeLoading = signal(false);
  readonly securityMessage = signal<string | null>(null);
  readonly securityError = signal<string | null>(null);
  readonly changePinLoading = signal(false);
  readonly showSecurityPins = signal(false);

  readonly changePinForm = this.fb.nonNullable.group({
    currentPin: ['', [Validators.required, Validators.pattern(/^\d{4}$/)]],
    newPin: ['', [Validators.required, Validators.pattern(/^\d{4}$/)]],
    confirmPin: ['', [Validators.required, Validators.pattern(/^\d{4}$/)]],
  });

  // Deposit state
  readonly depositLoading = signal(false);
  readonly depositError = signal<string | null>(null);
  readonly depositReceipt = signal<TransactionItem | null>(null);
  private depositIdempotencyKey = '';

  readonly depositForm = this.fb.nonNullable.group({
    amount: [
      '',
      [Validators.required, Validators.min(1), Validators.max(10000), Validators.pattern(/^\d+(\.\d{1,2})?$/)],
    ],
    concept: ['', [Validators.maxLength(140)]],
  });

  // Transfer 2-step + receipt state
  readonly transferStep = signal<TransferStep>(1);
  readonly lookupLoading = signal(false);
  readonly lookupError = signal<string | null>(null);
  readonly foundRecipient = signal<RecipientLookup | null>(null);

  readonly transferLoading = signal(false);
  readonly transferError = signal<string | null>(null);
  readonly transferReceipt = signal<TransactionItem | null>(null);
  readonly showTransferPin = signal(false);
  private transferIdempotencyKey = '';

  readonly lookupForm = this.fb.nonNullable.group({
    identifier: ['', [Validators.required, Validators.pattern(/^\d{9,10}$/)]],
  });

  readonly transferForm = this.fb.nonNullable.group({
    amount: [
      '',
      [Validators.required, Validators.min(0.1), Validators.max(2000), Validators.pattern(/^\d+(\.\d{1,2})?$/)],
    ],
    concept: ['', [Validators.maxLength(140)]],
    pin: ['', [Validators.required, Validators.pattern(/^\d{4}$/)]],
  });

  // QR state
  readonly qrDataUrl = signal<string | null>(null);
  readonly qrError = signal<string | null>(null);

  readonly firstName = computed(() => {
    const full = this.wallet()?.fullName || this.authService.currentUser()?.fullName || 'Usuario';
    return full.trim().split(/\s+/)[0];
  });

  readonly filteredTransactions = computed(() => {
    const query = this.normalizeSearchText(this.searchQuery());
    const items = this.transactions();
    if (!query) {
      return items;
    }

    return items.filter((tx) => {
      const searchable = this.normalizeSearchText(
        `${tx.counterpartyName} ${tx.senderName} ${tx.receiverName} ${tx.concept} ${tx.operationCode}`
      );
      return searchable.includes(query);
    });
  });

  readonly quickAmounts = [50, 100, 200, 500];

  ngOnInit(): void {
    this.loadWallet();
    this.loadTransactions('ALL');
    this.loadRecentContacts();
  }

  loadWallet(): void {
    this.loadingWallet.set(true);
    this.dashboardError.set(null);
    this.walletService.getMyWallet().subscribe({
      next: (summary) => {
        this.wallet.set(summary);
        this.loadingWallet.set(false);
      },
      error: (err: unknown) => {
        this.loadingWallet.set(false);
        this.dashboardError.set(this.extractError(err, 'No se pudo cargar tu billetera.'));
      },
    });
  }

  loadTransactions(filter: TransactionFilter): void {
    this.activeFilter.set(filter);
    this.loadingTransactions.set(true);
    this.walletService.getTransactions(filter).subscribe({
      next: (items) => {
        this.transactions.set(items);
        this.loadingTransactions.set(false);
      },
      error: (err: unknown) => {
        this.loadingTransactions.set(false);
        this.dashboardError.set(this.extractError(err, 'No se pudo cargar tu historial de movimientos.'));
      },
    });
  }

  loadRecentContacts(): void {
    this.loadingContacts.set(true);
    this.walletService.getRecentContacts().subscribe({
      next: (contacts) => {
        this.recentContacts.set(contacts);
        this.loadingContacts.set(false);
      },
      error: () => {
        this.loadingContacts.set(false);
      },
    });
  }

  onSearchInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.searchQuery.set(input.value);
  }

  clearSearch(): void {
    this.searchQuery.set('');
  }

  toggleBalanceVisibility(): void {
    this.hideBalance.update((v) => !v);
  }

  logout(): void {
    this.authService.logout(true);
  }

  async copyText(text: string | undefined, target: 'account' | 'code'): Promise<void> {
    if (!text) return;
    try {
      await navigator.clipboard.writeText(text);
      if (target === 'account') {
        this.copiedAccount.set(true);
        setTimeout(() => this.copiedAccount.set(false), 2000);
      } else {
        this.copiedCode.set(true);
        setTimeout(() => this.copiedCode.set(false), 2000);
      }
    } catch {
      // Clipboard API unavailable
    }
  }

  formatSoles(amount: number | null | undefined): string {
    const safe = Number(amount ?? 0);
    return `S/ ${safe.toLocaleString('en-US', {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    })}`;
  }

  formatDateTime(iso: string | undefined): string {
    if (!iso) return '';
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) return iso;
    return date.toLocaleString('es-PE', {
      day: '2-digit',
      month: 'short',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
      hour12: true,
    });
  }

  formatLockRemaining(totalSeconds: number | undefined): string {
    const secs = Math.max(0, Math.floor(totalSeconds ?? 0));
    const minutes = Math.floor(secs / 60);
    const rem = secs % 60;
    if (minutes > 0 && rem > 0) {
      return `${minutes} min ${rem} seg`;
    }
    if (minutes > 0) {
      return `${minutes} ${minutes === 1 ? 'minuto' : 'minutos'}`;
    }
    return `${rem} ${rem === 1 ? 'segundo' : 'segundos'}`;
  }

  getInitials(name: string | undefined): string {
    if (!name) return 'NP';
    const parts = name.trim().split(/\s+/);
    return ((parts[0]?.[0] ?? '') + (parts[1]?.[0] ?? parts[0]?.[1] ?? '')).toUpperCase();
  }

  getShortName(fullName: string): string {
    const parts = fullName.trim().split(/\s+/);
    if (parts.length <= 1) return fullName;
    return `${parts[0]} ${parts[1][0]}.`;
  }

  // ---- Modals ----

  closeModal(): void {
    this.activeModal.set('none');
    this.selectedTransaction.set(null);
  }

  openDetailModal(tx: TransactionItem): void {
    this.selectedTransaction.set(tx);
    this.copiedCode.set(false);
    this.activeModal.set('detail');
  }

  downloadTransactionImage(tx: TransactionItem): void {
    downloadReceiptPng(tx, this.formatSoles(tx.amount), this.formatDateTime(tx.createdAt));
  }

  // ---- Security & Profile Modal ----

  openSecurityModal(): void {
    this.securityMessage.set(null);
    this.securityError.set(null);
    this.showSecurityPins.set(false);
    this.changePinForm.reset({ currentPin: '', newPin: '', confirmPin: '' });
    this.activeModal.set('security');

    this.walletService.getSecuritySettings().subscribe({
      next: (settings) => this.applySecuritySettingsToWallet(settings),
      error: () => {
        // Use latest cached wallet values
      },
    });
  }

  toggleFreezeTransfers(): void {
    const current = this.wallet()?.transfersFrozen ?? false;
    this.freezeLoading.set(true);
    this.securityError.set(null);
    this.securityMessage.set(null);

    this.walletService.freezeTransfers(!current).subscribe({
      next: (settings) => {
        this.freezeLoading.set(false);
        this.applySecuritySettingsToWallet(settings);
        if (settings.message) {
          this.securityMessage.set(settings.message);
        }
      },
      error: (err: unknown) => {
        this.freezeLoading.set(false);
        this.securityError.set(this.extractError(err, 'No se pudo actualizar el estado de envíos.'));
      },
    });
  }

  onSecurityPinDigits(field: 'currentPin' | 'newPin' | 'confirmPin', event: Event): void {
    const input = event.target as HTMLInputElement;
    const digits = input.value.replace(/\D/g, '').slice(0, 4);
    if (input.value !== digits) {
      input.value = digits;
    }
    this.changePinForm.controls[field].setValue(digits, { emitEvent: false });
  }

  submitChangePin(): void {
    this.securityError.set(null);
    this.securityMessage.set(null);

    if (this.changePinForm.invalid) {
      this.changePinForm.markAllAsTouched();
      return;
    }

    const { currentPin, newPin, confirmPin } = this.changePinForm.getRawValue();
    if (newPin !== confirmPin) {
      this.securityError.set('El nuevo PIN y su confirmación no coinciden.');
      return;
    }

    this.changePinLoading.set(true);
    this.walletService.changePin({ currentPin, newPin }).subscribe({
      next: (settings) => {
        this.changePinLoading.set(false);
        this.applySecuritySettingsToWallet(settings);
        this.changePinForm.reset({ currentPin: '', newPin: '', confirmPin: '' });
        this.securityMessage.set(settings.message || 'PIN transaccional actualizado correctamente.');
      },
      error: (err: unknown) => {
        this.changePinLoading.set(false);
        this.securityError.set(this.extractError(err, 'No se pudo cambiar el PIN transaccional.'));
        this.loadWallet();
      },
    });
  }

  private applySecuritySettingsToWallet(settings: SecuritySettingsResponse): void {
    const w = this.wallet();
    if (!w) return;
    this.wallet.set({
      ...w,
      transfersFrozen: settings.transfersFrozen,
      failedPinAttempts: settings.failedPinAttempts,
      pinLocked: settings.pinLocked,
      pinLockedUntil: settings.pinLockedUntil,
      remainingLockSeconds: settings.remainingLockSeconds,
    });
  }

  // ---- Deposit Flow ----

  openDepositModal(): void {
    this.depositForm.reset({ amount: '', concept: '' });
    this.depositError.set(null);
    this.depositReceipt.set(null);
    this.depositIdempotencyKey = this.walletService.createIdempotencyKey();
    this.activeModal.set('deposit');
  }

  selectQuickDeposit(value: number): void {
    this.depositForm.controls.amount.setValue(value.toFixed(2));
    this.depositIdempotencyKey = this.walletService.createIdempotencyKey();
  }

  onDepositAmountChange(): void {
    this.depositIdempotencyKey = this.walletService.createIdempotencyKey();
  }

  submitDeposit(): void {
    this.depositError.set(null);
    if (this.depositForm.invalid) {
      this.depositForm.markAllAsTouched();
      return;
    }

    const raw = this.depositForm.getRawValue();
    const numericAmount = Number(raw.amount);

    this.depositLoading.set(true);
    this.walletService
      .deposit({
        amount: numericAmount,
        concept: raw.concept.trim() || undefined,
        idempotencyKey: this.depositIdempotencyKey,
      })
      .subscribe({
        next: (tx) => {
          this.depositLoading.set(false);
          this.depositReceipt.set(tx);
          if (tx.resultingBalance !== null && this.wallet()) {
            this.wallet.set({ ...this.wallet()!, balance: tx.resultingBalance });
          } else {
            this.loadWallet();
          }
          this.loadTransactions(this.activeFilter());
        },
        error: (err: unknown) => {
          this.depositLoading.set(false);
          this.depositError.set(this.extractError(err, 'No se pudo completar la recarga.'));
        },
      });
  }

  // ---- Transfer 2-Step + Receipt Flow ----

  openTransferModal(): void {
    this.transferStep.set(1);
    this.lookupForm.reset({ identifier: '' });
    this.transferForm.reset({ amount: '', concept: '', pin: '' });
    this.lookupError.set(null);
    this.transferError.set(null);
    this.foundRecipient.set(null);
    this.transferReceipt.set(null);
    this.showTransferPin.set(false);
    this.transferIdempotencyKey = '';
    this.activeModal.set('transfer');
    this.loadRecentContacts();
  }

  selectRecentContact(contact: RecipientLookup): void {
    this.lookupError.set(null);
    this.lookupForm.controls.identifier.setValue(contact.phone);
    this.foundRecipient.set(contact);
  }

  onIdentifierDigits(event: Event): void {
    const input = event.target as HTMLInputElement;
    const digits = input.value.replace(/\D/g, '').slice(0, 10);
    if (input.value !== digits) {
      input.value = digits;
    }
    this.lookupForm.controls.identifier.setValue(digits, { emitEvent: false });
    if (this.foundRecipient()) {
      this.foundRecipient.set(null);
    }
    this.lookupError.set(null);
  }

  searchRecipient(): void {
    this.lookupError.set(null);
    this.foundRecipient.set(null);
    if (this.lookupForm.invalid) {
      this.lookupForm.markAllAsTouched();
      return;
    }

    const identifier = this.lookupForm.controls.identifier.value.trim();
    this.lookupLoading.set(true);

    this.walletService.lookupRecipient(identifier).subscribe({
      next: (recipient) => {
        this.lookupLoading.set(false);
        this.foundRecipient.set(recipient);
      },
      error: (err: unknown) => {
        this.lookupLoading.set(false);
        this.lookupError.set(this.extractError(err, 'No se encontró ningún destinatario con ese dato.'));
      },
    });
  }

  proceedToTransferStep2(): void {
    if (!this.foundRecipient()) return;
    this.transferError.set(null);
    this.transferForm.reset({ amount: '', concept: '', pin: '' });
    this.transferIdempotencyKey = this.walletService.createIdempotencyKey();
    this.transferStep.set(2);
  }

  backToTransferStep1(): void {
    this.transferError.set(null);
    this.transferStep.set(1);
  }

  onTransferAmountChange(): void {
    this.transferIdempotencyKey = this.walletService.createIdempotencyKey();
    this.transferError.set(null);
  }

  onPinDigits(event: Event): void {
    const input = event.target as HTMLInputElement;
    const digits = input.value.replace(/\D/g, '').slice(0, 4);
    if (input.value !== digits) {
      input.value = digits;
    }
    this.transferForm.controls.pin.setValue(digits, { emitEvent: false });
  }

  submitTransfer(): void {
    this.transferError.set(null);
    const recipient = this.foundRecipient();
    if (!recipient) {
      this.transferStep.set(1);
      return;
    }

    if (this.transferForm.invalid) {
      this.transferForm.markAllAsTouched();
      return;
    }

    const raw = this.transferForm.getRawValue();
    const amount = Number(raw.amount);

    if (amount > 2000) {
      this.transferError.set('El límite máximo por transferencia es S/ 2,000.00.');
      return;
    }

    const currentBalance = this.wallet()?.balance ?? 0;
    if (amount > currentBalance) {
      this.transferError.set('Saldo insuficiente para realizar esta transferencia.');
      return;
    }

    if (!this.transferIdempotencyKey) {
      this.transferIdempotencyKey = this.walletService.createIdempotencyKey();
    }

    this.transferLoading.set(true);
    this.walletService
      .transfer({
        recipientIdentifier: recipient.accountNumber,
        amount,
        concept: raw.concept.trim() || undefined,
        pin: raw.pin,
        idempotencyKey: this.transferIdempotencyKey,
      })
      .subscribe({
        next: (tx) => {
          this.transferLoading.set(false);
          this.transferReceipt.set(tx);
          this.transferStep.set(3);
          this.copiedCode.set(false);
          if (tx.resultingBalance !== null && this.wallet()) {
            this.wallet.set({
              ...this.wallet()!,
              balance: tx.resultingBalance,
              failedPinAttempts: 0,
              pinLocked: false,
              pinLockedUntil: null,
              remainingLockSeconds: 0,
            });
          } else {
            this.loadWallet();
          }
          this.loadTransactions(this.activeFilter());
          this.loadRecentContacts();
        },
        error: (err: unknown) => {
          this.transferLoading.set(false);
          this.transferError.set(this.extractError(err, 'No se pudo completar la transferencia.'));
          this.loadWallet();
        },
      });
  }

  // ---- QR Modal ----

  async openQrModal(): Promise<void> {
    this.activeModal.set('qr');
    this.qrError.set(null);
    this.qrDataUrl.set(null);

    const w = this.wallet();
    if (!w) {
      this.qrError.set('Aún estamos cargando los datos de tu billetera.');
      return;
    }

    const qrPayload = JSON.stringify({
      app: 'NovaPay',
      currency: 'PEN',
      accountNumber: w.accountNumber,
      phone: w.phone,
      holder: w.fullName,
    });

    try {
      const dataUrl = await QRCode.toDataURL(qrPayload, {
        width: 240,
        margin: 2,
        color: {
          dark: '#0B1120',
          light: '#FFFFFF',
        },
      });
      this.qrDataUrl.set(dataUrl);
    } catch {
      this.qrError.set('No se pudo generar el código QR en este momento.');
    }
  }

  downloadQr(): void {
    const url = this.qrDataUrl();
    const account = this.wallet()?.accountNumber ?? 'novapay';
    if (!url) return;
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = `NovaPay-QR-${account}.png`;
    anchor.click();
  }

  private normalizeSearchText(text: string): string {
    return text
      .trim()
      .toLowerCase()
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '');
  }

  private extractError(err: unknown, fallback: string): string {
    if (err instanceof HttpErrorResponse) {
      const apiErr = err.error as ApiErrorResponse | null;
      if (apiErr?.message) {
        return apiErr.message;
      }
      if (err.status === 0) {
        return 'Sin conexión con el servidor de NovaPay (http://localhost:8080).';
      }
    }
    return fallback;
  }
}
