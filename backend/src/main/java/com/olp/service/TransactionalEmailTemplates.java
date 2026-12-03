package com.olp.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import com.olp.dto.InvoiceResponse;
import org.springframework.web.util.HtmlUtils;

/** Email-safe tables and inline styles matching the Focotech sign-in palette. */
final class TransactionalEmailTemplates {
    private TransactionalEmailTemplates() {}

    static String otp(String email, String name, String code, String purpose, int expiryMinutes) {
        String displayName = name != null && !name.isBlank() ? name.trim() : email;
        boolean reset = "Password Reset".equalsIgnoreCase(purpose);
        String title = reset ? "Let's get you back in." : "Your next step starts here.";
        String content = """
                <p style="margin:0 0 16px;font-size:16px;line-height:26px;color:#45413a;">Hello, <strong>%s</strong></p>
                <p style="margin:0 0 24px;font-size:16px;line-height:26px;color:#45413a;">Enter this code on Focotech to complete your <strong>%s</strong>.</p>
                <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="border:2px solid #1d1c1a;border-radius:16px;background:#ede4d4;">
                  <tr><td align="center" style="padding:24px 12px;">
                    <p style="margin:0 0 12px;font-size:12px;font-weight:700;letter-spacing:2px;color:#45413a;">YOUR ONE-TIME CODE</p>
                    <p style="margin:0;font:800 38px/1.3 Consolas,monospace;letter-spacing:6px;color:#173a9e;">%s</p>
                    <p style="margin:12px 0 0;font-size:14px;line-height:22px;color:#45413a;">Valid for %d minutes &bull; One-time use only</p>
                  </td></tr>
                </table>
                <p style="margin:20px 0 0;font-size:14px;line-height:22px;color:#6f6a61;word-break:break-word;">Requested for %s</p>
                <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="margin-top:24px;background:#fff1c7;border-left:4px solid #ffc62e;">
                  <tr><td style="padding:16px;font-size:14px;line-height:22px;color:#45413a;"><strong>Keep this code to yourself.</strong><br>Focotech staff will never ask for your verification code.</td></tr>
                </table>
                <p style="margin:24px 0 0;font-size:14px;line-height:22px;color:#6f6a61;">If you didn't request this, you can safely ignore this email. Your password has not changed.</p>
                """.formatted(escape(displayName), escape(purpose), escape(code), expiryMinutes, escape(email));
        return layout("Your Focotech verification code", reset ? "ACCOUNT RECOVERY" : "ACCOUNT VERIFICATION", title,
                "A small step. Back to learning.", content);
    }

    static String payment(String name, String email, String course, String invoice, String transaction,
                          String order, BigDecimal amount, BigDecimal taxDivisor, String issuedAt) {
        BigDecimal total = (amount == null ? BigDecimal.ZERO : amount.max(BigDecimal.ZERO)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal base = total.divide(taxDivisor, 2, RoundingMode.HALF_UP);
        BigDecimal tax = total.subtract(base);
        BigDecimal cgst = tax.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        String content = """
                <p style="margin:0 0 16px;font-size:16px;line-height:26px;color:#45413a;">Hello, <strong>%s</strong></p>
                <p style="margin:0 0 24px;font-size:16px;line-height:26px;color:#45413a;">Your enrollment is confirmed. Your course is ready in your student dashboard.</p>
                <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="border:2px solid #1d1c1a;border-radius:16px;">
                  <tr><td style="padding:22px;background:#e3eaff;border-bottom:2px solid #1d1c1a;">
                    <p style="margin:0 0 8px;font-size:12px;letter-spacing:2px;font-weight:700;color:#173a9e;">YOUR COURSE</p>
                    <h2 style="margin:0;font-size:24px;line-height:32px;color:#1d1c1a;">%s</h2>
                  </td></tr>
                  <tr><td style="padding:22px;">
                    <table width="100%%" cellspacing="0" cellpadding="0" style="font-size:14px;line-height:22px;">
                      %s%s%s
                      <tr><td style="padding:14px 0 0;border-top:2px solid #1d1c1a;font-size:16px;font-weight:700;">Total paid</td><td align="right" style="padding:14px 0 0;border-top:2px solid #1d1c1a;font-size:26px;font-weight:800;white-space:nowrap;">&#8377;%s</td></tr>
                    </table>
                  </td></tr>
                </table>
                <table width="100%%" cellspacing="0" cellpadding="0" style="margin-top:24px;font-size:14px;line-height:22px;table-layout:fixed;">
                  %s%s%s%s
                </table>
                <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="margin-top:24px;background:#dbf1e3;border-left:4px solid #1e9a55;">
                  <tr><td style="padding:16px;font-size:14px;line-height:22px;color:#12673a;"><strong>Your invoice is attached.</strong><br>Open the HTML receipt to view the details or print it as a PDF. You can also find it in Transactions on your student dashboard.</td></tr>
                </table>
                <p style="margin:24px 0 0;font-size:14px;line-height:22px;color:#6f6a61;word-break:break-word;">Receipt sent to %s. Keep it for your records.</p>
                """.formatted(escape(name), escape(course),
                row("Taxable base value", "₹" + base.toPlainString()),
                row("CGST", "₹" + cgst.toPlainString()),
                row("SGST", "₹" + tax.subtract(cgst).toPlainString()), total.toPlainString(),
                row("Invoice", invoice), row("Order reference", order), row("Transaction", transaction),
                row("Issued", issuedAt), escape(email));
        return layout("Your Focotech enrollment and invoice", "ENROLLMENT CONFIRMED", "You're in. Keep growing.",
                "One more step towards what comes next.", content);
    }

    static String invoice(InvoiceResponse inv) {
        BigDecimal cgst = inv.getGstAmount().divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        String content = """
                <div class="receipt-actions" style="margin:0 0 24px;">
                  <button type="button" onclick="window.print()" style="padding:12px 18px;border:0;border-radius:24px;background:#2453e0;color:#fff;font-size:14px;font-weight:700;cursor:pointer;">Print / Save as PDF</button>
                  <button type="button" onclick="downloadReceiptFile()" style="margin-top:8px;padding:12px 18px;border:0;border-radius:24px;background:#1d1c1a;color:#fff;font-size:14px;font-weight:700;cursor:pointer;">Download receipt</button>
                </div>
                <p style="margin:0 0 24px;padding:14px;background:#fff1c7;border-left:4px solid #ffc62e;font-size:14px;line-height:22px;">Simulation receipt. This is not a statutory tax invoice.</p>
                <p style="margin:0 0 8px;font-size:12px;font-weight:700;letter-spacing:2px;color:#6f6a61;">BILLED TO</p>
                <h2 style="margin:0 0 8px;font-size:24px;line-height:32px;">%s</h2>
                <p style="margin:0 0 24px;font-size:14px;line-height:22px;word-break:break-word;color:#45413a;">%s</p>
                <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="border:2px solid #1d1c1a;border-radius:16px;">
                  <tr><td style="padding:22px;background:#e3eaff;border-bottom:2px solid #1d1c1a;">
                    <p style="margin:0 0 8px;font-size:12px;letter-spacing:2px;font-weight:700;color:#173a9e;">YOUR COURSE</p>
                    <h2 style="margin:0;font-size:24px;line-height:32px;">%s</h2>
                    <p style="margin:8px 0 0;font-size:14px;line-height:22px;color:#45413a;">%s</p>
                  </td></tr>
                  <tr><td style="padding:22px;">
                    <table width="100%%" cellspacing="0" cellpadding="0" style="font-size:14px;line-height:22px;">%s%s%s
                      <tr><th scope="row" align="left" style="padding:14px 0 0;border-top:2px solid #1d1c1a;font-size:16px;">Total paid</th><td align="right" style="padding:14px 0 0;border-top:2px solid #1d1c1a;font-size:26px;font-weight:800;">%s</td></tr>
                    </table>
                  </td></tr>
                </table>
                <table width="100%%" cellspacing="0" cellpadding="0" style="margin-top:24px;font-size:14px;line-height:22px;table-layout:fixed;">%s%s%s%s%s%s%s</table>
                <p style="margin:24px 0 0;padding:16px;background:#dbf1e3;border-left:4px solid #1e9a55;font-size:14px;line-height:22px;color:#12673a;">Keep this receipt for your records. A copy is available in Transactions on your student dashboard.</p>
                <script>
                  function downloadReceiptFile() {
                    var blob = new Blob(['<!DOCTYPE html>\\n' + document.documentElement.outerHTML], {type:'text/html;charset=utf-8'});
                    var url = URL.createObjectURL(blob);
                    var link = document.createElement('a');
                    link.href = url;
                    link.download = document.title.replace(/[^a-zA-Z0-9_-]/g, '_') + '.html';
                    document.body.appendChild(link);
                    link.click();
                    link.remove();
                    setTimeout(function(){ URL.revokeObjectURL(url); }, 1000);
                  }
                </script>
                """.formatted(escape(inv.getStudentName()), escape(inv.getStudentEmail()),
                escape(inv.getCourseTitle()), escape(inv.getInstructorName()),
                row("Taxable base value", money(inv.getBaseAmount(), inv.getCurrency())),
                row("CGST:", money(cgst, inv.getCurrency())),
                row("SGST:", money(inv.getGstAmount().subtract(cgst), inv.getCurrency())),
                escape(money(inv.getTotalAmount(), inv.getCurrency())),
                row("Invoice", inv.getInvoiceNumber()), row("Order reference", inv.getOrderId()),
                row("Transaction", inv.getPaymentId()), row("Payment method", inv.getPaymentMethod()),
                row("Issued", inv.getIssuedAt() == null ? null : inv.getIssuedAt().format(DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a"))),
                row("GSTIN (simulation)", inv.getGstin()), row("HSN / SAC", inv.getHsnCode()));
        return layout("Tax Invoice - " + inv.getInvoiceNumber(), "YOUR COURSE RECEIPT", "A step worth keeping.",
                "Your learning journey, on the record.", content);
    }

    private static String money(BigDecimal value, String currency) {
        return ("INR".equals(currency) ? "₹" : currency + " ")
                + value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String row(String label, String value) {
        return "<tr><th scope=\"row\" align=\"left\" style=\"width:42%;padding:6px 8px 6px 0;font-weight:400;color:#6f6a61;vertical-align:top;\">"
                + escape(label) + "</th><td align=\"right\" style=\"padding:6px 0;color:#1d1c1a;word-break:break-word;\">"
                + escape(value == null || value.isBlank() ? "Not available" : value) + "</td></tr>";
    }

    private static String layout(String preheader, String label, String title, String subtitle, String content) {
        return """
                <!DOCTYPE html>
                <html lang="en"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>%s</title>
                <style>@media only screen and (max-width:480px){.email-pad{padding:24px 20px!important}.email-title{font-size:32px!important;line-height:38px!important}.email-outer{padding:16px 8px!important}}
                @media print{html,body{-webkit-print-color-adjust:exact;print-color-adjust:exact}.receipt-actions{display:none!important}.email-outer{padding:0!important}tr{break-inside:avoid}}</style>
                </head><body style="margin:0;padding:0;background:#f5efe4;color:#1d1c1a;font-family:'Plus Jakarta Sans',Arial,Helvetica,sans-serif;">
                <div style="display:none;max-height:0;overflow:hidden;mso-hide:all;">%s</div>
                <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="background:#f5efe4;"><tr><td class="email-outer" align="center" style="padding:40px 16px;">
                  <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="max-width:600px;background:#fffcf6;border:2px solid #1d1c1a;border-radius:20px;overflow:hidden;box-shadow:7px 7px 0 #1d1c1a;">
                    <tr><td class="email-pad" style="padding:30px 32px;background:#1d1c1a;color:#fffcf6;">
                      <table role="presentation" cellspacing="0" cellpadding="0"><tr><td align="center" width="36" height="36" style="background:#ffc62e;border-radius:10px;color:#1d1c1a;font-size:23px;font-weight:800;">f.</td><td style="padding-left:10px;font-size:22px;font-weight:800;letter-spacing:-.5px;color:#fffcf6;">focotech</td></tr></table>
                      <p style="margin:30px 0 12px;font-size:12px;letter-spacing:2px;font-weight:700;color:#ffc62e;">%s</p>
                      <h1 class="email-title" style="margin:0;font-family:'Bricolage Grotesque','Plus Jakarta Sans',Arial,sans-serif;font-size:40px;line-height:46px;letter-spacing:-1.4px;font-weight:800;color:#fffcf6;">%s</h1>
                      <p style="margin:14px 0 0;font-size:16px;line-height:25px;color:#cfc8bb;">%s</p>
                    </td></tr>
                    <tr><td><table role="presentation" width="100%%" cellspacing="0" cellpadding="0"><tr><td width="44%%" height="6" style="background:#2453e0;"></td><td width="28%%" style="background:#ffc62e;"></td><td width="28%%" style="background:#1e9a55;"></td></tr></table></td></tr>
                    <tr><td class="email-pad" style="padding:32px;">%s</td></tr>
                    <tr><td class="email-pad" style="padding:22px 32px;border-top:1px solid #e2d8c6;background:#ede4d4;">
                      <p style="margin:0 0 6px;font-size:14px;font-weight:700;color:#1d1c1a;">Focotech &bull; Learn. Build. Become.</p>
                      <p style="margin:0;font-size:12px;line-height:20px;color:#6f6a61;">This is an automated email from your learning platform.</p>
                    </td></tr>
                  </table>
                </td></tr></table></body></html>
                """.formatted(escape(preheader), escape(preheader), escape(label), escape(title), escape(subtitle), content);
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value == null ? "" : value);
    }
}
