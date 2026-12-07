import { TransactionItem } from '../models/wallet.models';

function drawRoundedRect(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  width: number,
  height: number,
  radius: number
): void {
  ctx.beginPath();
  ctx.moveTo(x + radius, y);
  ctx.lineTo(x + width - radius, y);
  ctx.quadraticCurveTo(x + width, y, x + width, y + radius);
  ctx.lineTo(x + width, y + height - radius);
  ctx.quadraticCurveTo(x + width, y + height, x + width - radius, y + height);
  ctx.lineTo(x + radius, y + height);
  ctx.quadraticCurveTo(x, y + height, x, y + height - radius);
  ctx.lineTo(x, y + radius);
  ctx.quadraticCurveTo(x, y, x + radius, y);
  ctx.closePath();
}

function truncateText(ctx: CanvasRenderingContext2D, text: string, maxWidth: number): string {
  if (ctx.measureText(text).width <= maxWidth) {
    return text;
  }
  let truncated = text;
  while (truncated.length > 3 && ctx.measureText(truncated + '…').width > maxWidth) {
    truncated = truncated.slice(0, -1);
  }
  return truncated + '…';
}

export function downloadReceiptPng(
  tx: TransactionItem,
  formattedAmount: string,
  formattedDate: string
): void {
  const width = 560;
  const height = 700;
  const scale = 2;

  const canvas = document.createElement('canvas');
  canvas.width = width * scale;
  canvas.height = height * scale;

  const ctx = canvas.getContext('2d');
  if (!ctx) return;
  ctx.scale(scale, scale);

  // Canvas outer backdrop
  ctx.fillStyle = '#060913';
  ctx.fillRect(0, 0, width, height);

  // Subtle ambient glow
  const glowBlue = ctx.createRadialGradient(90, 90, 10, 90, 90, 260);
  glowBlue.addColorStop(0, 'rgba(37, 99, 235, 0.24)');
  glowBlue.addColorStop(1, 'rgba(6, 9, 19, 0)');
  ctx.fillStyle = glowBlue;
  ctx.fillRect(0, 0, width, height);

  const glowEmerald = ctx.createRadialGradient(470, 110, 10, 470, 110, 240);
  glowEmerald.addColorStop(0, 'rgba(16, 185, 129, 0.22)');
  glowEmerald.addColorStop(1, 'rgba(6, 9, 19, 0)');
  ctx.fillStyle = glowEmerald;
  ctx.fillRect(0, 0, width, height);

  // Main card container
  const cardX = 28;
  const cardY = 28;
  const cardW = width - 56;
  const cardH = height - 56;

  drawRoundedRect(ctx, cardX, cardY, cardW, cardH, 24);
  ctx.fillStyle = '#10192D';
  ctx.fill();
  ctx.lineWidth = 1.5;
  ctx.strokeStyle = 'rgba(148, 163, 184, 0.22)';
  ctx.stroke();

  // Top gradient bar clipped inside card
  ctx.save();
  drawRoundedRect(ctx, cardX, cardY, cardW, cardH, 24);
  ctx.clip();
  const topGrad = ctx.createLinearGradient(cardX, cardY, cardX + cardW, cardY);
  topGrad.addColorStop(0, '#2563EB');
  topGrad.addColorStop(1, '#10B981');
  ctx.fillStyle = topGrad;
  ctx.fillRect(cardX, cardY, cardW, 7);
  ctx.restore();

  // Brand header
  const logoX = cardX + 28;
  const logoY = cardY + 30;
  drawRoundedRect(ctx, logoX, logoY, 38, 38, 11);
  const iconGrad = ctx.createLinearGradient(logoX, logoY, logoX + 38, logoY + 38);
  iconGrad.addColorStop(0, '#2563EB');
  iconGrad.addColorStop(1, '#10B981');
  ctx.fillStyle = iconGrad;
  ctx.fill();

  ctx.fillStyle = '#FFFFFF';
  ctx.font = '800 18px "Plus Jakarta Sans", -apple-system, sans-serif';
  ctx.textAlign = 'center';
  ctx.textBaseline = 'middle';
  ctx.fillText('N', logoX + 19, logoY + 20);

  ctx.textAlign = 'left';
  ctx.font = '800 20px "Plus Jakarta Sans", -apple-system, sans-serif';
  ctx.fillStyle = '#F8FAFC';
  ctx.fillText('Nova', logoX + 48, logoY + 20);
  const novaWidth = ctx.measureText('Nova').width;
  ctx.fillStyle = '#34D399';
  ctx.fillText('Pay', logoX + 48 + novaWidth, logoY + 20);

  ctx.textAlign = 'right';
  ctx.font = '600 12px "Plus Jakarta Sans", -apple-system, sans-serif';
  ctx.fillStyle = '#94A3B8';
  ctx.fillText('COMPROBANTE DE OPERACIÓN', cardX + cardW - 28, logoY + 20);

  // Checkmark circle
  const centerX = width / 2;
  const checkY = cardY + 126;
  ctx.beginPath();
  ctx.arc(centerX, checkY, 28, 0, Math.PI * 2);
  ctx.fillStyle = 'rgba(16, 185, 129, 0.16)';
  ctx.fill();
  ctx.lineWidth = 2;
  ctx.strokeStyle = '#10B981';
  ctx.stroke();

  ctx.beginPath();
  ctx.moveTo(centerX - 11, checkY + 1);
  ctx.lineTo(centerX - 3, checkY + 9);
  ctx.lineTo(centerX + 12, checkY - 8);
  ctx.lineWidth = 3;
  ctx.lineCap = 'round';
  ctx.lineJoin = 'round';
  ctx.strokeStyle = '#34D399';
  ctx.stroke();

  // Operation label & amount
  const subtitle =
    tx.type === 'DEPOSIT'
      ? 'Recarga acreditada'
      : tx.direction === 'INCOME'
        ? 'Transferencia recibida'
        : 'Transferencia enviada';

  ctx.textAlign = 'center';
  ctx.font = '700 14px "Plus Jakarta Sans", -apple-system, sans-serif';
  ctx.fillStyle = '#6EE7B7';
  ctx.fillText(subtitle, centerX, checkY + 48);

  const sign = tx.direction === 'INCOME' ? '+' : '-';
  ctx.font = '800 36px "JetBrains Mono", ui-monospace, monospace';
  ctx.fillStyle = tx.direction === 'INCOME' ? '#34D399' : '#FB7185';
  ctx.fillText(`${sign} ${formattedAmount}`, centerX, checkY + 92);

  // Details box
  const boxX = cardX + 28;
  const boxY = checkY + 126;
  const boxW = cardW - 56;
  const rows: Array<{ label: string; value: string; mono?: boolean }> = [
    { label: 'Código único', value: tx.operationCode, mono: true },
    { label: 'Estado', value: tx.status === 'COMPLETED' ? 'Completada' : 'Fallida' },
    { label: 'Origen', value: `${tx.senderName} (${tx.senderAccount})` },
    { label: 'Destino', value: `${tx.receiverName} (${tx.receiverAccount})` },
    { label: 'Concepto', value: tx.concept || 'Sin concepto' },
    { label: 'Fecha y hora', value: formattedDate },
  ];

  const rowHeight = 46;
  const boxH = rows.length * rowHeight + 16;

  drawRoundedRect(ctx, boxX, boxY, boxW, boxH, 16);
  ctx.fillStyle = '#080E1C';
  ctx.fill();
  ctx.lineWidth = 1;
  ctx.strokeStyle = 'rgba(148, 163, 184, 0.14)';
  ctx.stroke();

  rows.forEach((row, index) => {
    const y = boxY + 8 + index * rowHeight + rowHeight / 2;

    if (index > 0) {
      ctx.beginPath();
      ctx.moveTo(boxX + 18, boxY + 8 + index * rowHeight);
      ctx.lineTo(boxX + boxW - 18, boxY + 8 + index * rowHeight);
      ctx.strokeStyle = 'rgba(148, 163, 184, 0.1)';
      ctx.lineWidth = 1;
      ctx.stroke();
    }

    ctx.textAlign = 'left';
    ctx.font = '500 13px "Plus Jakarta Sans", -apple-system, sans-serif';
    ctx.fillStyle = '#94A3B8';
    ctx.fillText(row.label, boxX + 18, y);

    ctx.textAlign = 'right';
    ctx.font = row.mono
      ? '700 13px "JetBrains Mono", ui-monospace, monospace'
      : '700 13px "Plus Jakarta Sans", -apple-system, sans-serif';
    ctx.fillStyle = row.mono ? '#93C5FD' : '#F8FAFC';
    const maxValWidth = boxW - 145;
    ctx.fillText(truncateText(ctx, row.value, maxValWidth), boxX + boxW - 18, y);
  });

  // Footer
  ctx.textAlign = 'center';
  ctx.font = '500 11.5px "Plus Jakarta Sans", -apple-system, sans-serif';
  ctx.fillStyle = '#64748B';
  ctx.fillText(
    'NovaPay · Billetera Digital en Soles (PEN) · Operación verificada',
    centerX,
    cardY + cardH - 26
  );

  // Trigger download
  const link = document.createElement('a');
  link.download = `Comprobante-${tx.operationCode}.png`;
  link.href = canvas.toDataURL('image/png');
  link.click();
}
