import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { AuthService } from '../../../core/services/auth.service';
import { ApiErrorResponse } from '../../../core/models/wallet.models';

@Component({
  selector: 'app-register',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './register.component.html',
  styleUrl: './register.component.css',
})
export class RegisterComponent {
  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);

  readonly loading = signal(false);
  readonly showPassword = signal(false);
  readonly showPin = signal(false);
  readonly errorMessage = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    fullName: ['', [Validators.required, Validators.minLength(3), Validators.maxLength(120)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(150)]],
    phone: ['', [Validators.required, Validators.pattern(/^\d{9}$/)]],
    password: ['', [Validators.required, Validators.minLength(6), Validators.maxLength(72)]],
    pin: ['', [Validators.required, Validators.pattern(/^\d{4}$/)]],
  });

  hasError(field: 'fullName' | 'email' | 'phone' | 'password' | 'pin'): boolean {
    const control = this.form.controls[field];
    return control.invalid && (control.dirty || control.touched);
  }

  onDigitsInput(field: 'phone' | 'pin', maxLength: number, event: Event): void {
    const input = event.target as HTMLInputElement;
    const digits = input.value.replace(/\D/g, '').slice(0, maxLength);
    if (input.value !== digits) {
      input.value = digits;
    }
    this.form.controls[field].setValue(digits, { emitEvent: false });
  }

  onSubmit(): void {
    this.errorMessage.set(null);
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.loading.set(true);
    const raw = this.form.getRawValue();

    this.authService
      .register({
        fullName: raw.fullName.trim(),
        email: raw.email.trim(),
        phone: raw.phone.trim(),
        password: raw.password,
        pin: raw.pin,
      })
      .subscribe({
        next: () => {
          this.loading.set(false);
          this.router.navigate(['/dashboard']);
        },
        error: (err: unknown) => {
          this.loading.set(false);
          this.errorMessage.set(this.extractErrorMessage(err));
        },
      });
  }

  private extractErrorMessage(err: unknown): string {
    if (err instanceof HttpErrorResponse) {
      const apiErr = err.error as ApiErrorResponse | null;
      if (apiErr?.message) {
        return apiErr.message;
      }
      if (err.status === 0) {
        return 'No se pudo conectar con el servidor de NovaPay. Verifica que el backend esté activo.';
      }
    }
    return 'No se pudo completar el registro. Intenta nuevamente.';
  }
}
