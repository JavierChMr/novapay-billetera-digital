export interface RegisterRequest {
  fullName: string;
  email: string;
  phone: string;
  password: string;
  pin: string;
}

export interface LoginRequest {
  identifier: string;
  password: string;
}

export interface AuthResponse {
  token: string;
  userId: string;
  fullName: string;
  email: string;
  phone: string;
  accountNumber: string;
  balance: number;
  currency: string;
}

export interface WalletSummary {
  walletId: string;
  accountNumber: string;
  balance: number;
  currency: string;
  fullName: string;
  email: string;
  phone: string;
  transfersFrozen: boolean;
  failedPinAttempts: number;
  pinLocked: boolean;
  pinLockedUntil: string | null;
  remainingLockSeconds: number;
}

export interface ChangePinRequest {
  currentPin: string;
  newPin: string;
}

export interface SecuritySettingsResponse {
  transfersFrozen: boolean;
  failedPinAttempts: number;
  pinLocked: boolean;
  pinLockedUntil: string | null;
  remainingLockSeconds: number;
  message: string | null;
}

export interface RecipientLookup {
  fullName: string;
  accountNumber: string;
  phone: string;
}

export interface DepositRequest {
  amount: number;
  concept?: string;
  idempotencyKey: string;
}

export interface TransferRequest {
  recipientIdentifier: string;
  amount: number;
  concept?: string;
  pin: string;
  idempotencyKey: string;
}

export type TransactionFilter = 'ALL' | 'INCOME' | 'EXPENSE';

export interface TransactionItem {
  id: string;
  operationCode: string;
  idempotencyKey: string;
  type: 'DEPOSIT' | 'TRANSFER';
  direction: 'INCOME' | 'EXPENSE';
  status: 'COMPLETED' | 'FAILED';
  amount: number;
  currency: string;
  concept: string;
  counterpartyName: string;
  counterpartyAccount: string;
  counterpartyPhone: string;
  senderName: string;
  senderAccount: string;
  receiverName: string;
  receiverAccount: string;
  createdAt: string;
  resultingBalance: number | null;
}

export interface ApiErrorResponse {
  status: number;
  error: string;
  message: string;
  fieldErrors?: Record<string, string>;
  timestamp?: string;
}
