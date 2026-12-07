import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  ChangePinRequest,
  DepositRequest,
  RecipientLookup,
  SecuritySettingsResponse,
  TransactionFilter,
  TransactionItem,
  TransferRequest,
  WalletSummary,
} from '../models/wallet.models';
import { API_BASE_URL } from './auth.service';

@Injectable({ providedIn: 'root' })
export class WalletService {
  private readonly http = inject(HttpClient);

  getMyWallet(): Observable<WalletSummary> {
    return this.http.get<WalletSummary>(`${API_BASE_URL}/wallets/me`);
  }

  lookupRecipient(identifier: string): Observable<RecipientLookup> {
    const clean = encodeURIComponent(identifier.trim());
    return this.http.get<RecipientLookup>(`${API_BASE_URL}/wallets/lookup/${clean}`);
  }

  getRecentContacts(): Observable<RecipientLookup[]> {
    return this.http.get<RecipientLookup[]>(`${API_BASE_URL}/wallets/recent-contacts`);
  }

  deposit(payload: DepositRequest): Observable<TransactionItem> {
    return this.http.post<TransactionItem>(`${API_BASE_URL}/wallets/deposit`, payload);
  }

  transfer(payload: TransferRequest): Observable<TransactionItem> {
    return this.http.post<TransactionItem>(`${API_BASE_URL}/wallets/transfer`, payload);
  }

  getTransactions(filter: TransactionFilter = 'ALL'): Observable<TransactionItem[]> {
    const params = new HttpParams().set('filter', filter);
    return this.http.get<TransactionItem[]>(`${API_BASE_URL}/wallets/transactions`, { params });
  }

  getSecuritySettings(): Observable<SecuritySettingsResponse> {
    return this.http.get<SecuritySettingsResponse>(`${API_BASE_URL}/security/settings`);
  }

  changePin(payload: ChangePinRequest): Observable<SecuritySettingsResponse> {
    return this.http.put<SecuritySettingsResponse>(`${API_BASE_URL}/security/pin`, payload);
  }

  freezeTransfers(frozen: boolean): Observable<SecuritySettingsResponse> {
    return this.http.patch<SecuritySettingsResponse>(`${API_BASE_URL}/security/freeze-transfers`, {
      frozen,
    });
  }

  createIdempotencyKey(): string {
    if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
      return crypto.randomUUID();
    }
    return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (char) => {
      const rand = (Math.random() * 16) | 0;
      const value = char === 'x' ? rand : (rand & 0x3) | 0x8;
      return value.toString(16);
    });
  }
}
