package com.avnagems.api.invoice;

import com.avnagems.api.common.PricingProperties;
import com.avnagems.api.common.PricingUtil;
import com.avnagems.api.order.Order;
import com.avnagems.api.order.OrderItem;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.stereotype.Service;

/**
 * Renders GST invoice PDFs for confirmed orders.
 *
 * <p>GST is a component broken out of the GST-inclusive order total, never an
 * addition onto it. Per line the GST is computed from the line's
 * <b>discount-scaled</b> gross — the stored {@code line_total} scaled by
 * {@code (subtotal − couponDiscount − prepaidDiscount) / subtotal} — using the
 * same {@link PricingUtil#discountScaledLineGst} basis the pricing engine uses
 * for the stored {@code gst_amount}, plus the COD-fee GST component. The invoice
 * GST total therefore equals the stored {@code order.gst_amount} and the printed
 * totals reconcile: {@code Subtotal − Coupon − Prepaid + COD = Invoice Total}
 * (Requirements 6.1, 6.2).</p>
 *
 * <p>Every monetary value derives exclusively from stored order data and static
 * {@link InvoiceProperties} configuration, and the invoice date derives from the
 * order's stored creation timestamp — never from the current time — so repeated
 * downloads of the same order's invoice produce identical monetary values and an
 * identical invoice date (Requirement 6.8).</p>
 */
@Service
public class InvoiceService {

    /** GST invoices are for the Indian business; dates render in IST. */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH).withZone(BUSINESS_ZONE);

    private static final Font TITLE_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
    private static final Font HEADER_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
    private static final Font BODY_FONT = FontFactory.getFont(FontFactory.HELVETICA, 10);
    private static final Font BOLD_BODY_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);

    private final InvoiceProperties invoiceProperties;
    private final PricingProperties pricingProperties;

    public InvoiceService(InvoiceProperties invoiceProperties, PricingProperties pricingProperties) {
        this.invoiceProperties = invoiceProperties;
        this.pricingProperties = pricingProperties;
    }

    /**
     * Renders the GST invoice PDF for the given order.
     *
     * <p>The caller is responsible for authorization and for ensuring the order is a
     * confirmed order; this method only renders stored data.</p>
     */
    public byte[] renderPdf(Order order) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 36, 36, 36, 36);
        try {
            PdfWriter.getInstance(document, out);
            document.open();

            addHeader(document, order);
            addLineItems(document, order);
            addTotals(document, order);

            document.close();
        } catch (DocumentException e) {
            throw new IllegalStateException("Failed to render invoice PDF for order " + order.getId(), e);
        }
        return out.toByteArray();
    }

    private void addHeader(Document document, Order order) throws DocumentException {
        Paragraph title = new Paragraph("TAX INVOICE", TITLE_FONT);
        title.setAlignment(Element.ALIGN_CENTER);
        title.setSpacingAfter(12f);
        document.add(title);

        // Business identity from static config (avna.invoice.*).
        document.add(new Paragraph(invoiceProperties.getLegalName(), BOLD_BODY_FONT));
        if (invoiceProperties.getAddress() != null && !invoiceProperties.getAddress().isBlank()) {
            document.add(new Paragraph(invoiceProperties.getAddress(), BODY_FONT));
        }
        document.add(new Paragraph("GSTIN: " + invoiceProperties.getGstin(), BODY_FONT));

        Paragraph orderMeta = new Paragraph();
        orderMeta.setSpacingBefore(10f);
        orderMeta.setSpacingAfter(10f);
        orderMeta.setFont(BODY_FONT);
        orderMeta.add(new Phrase("Order No: " + order.getId() + "\n", BODY_FONT));
        // Invoice date derives from the stored order confirmation timestamp, not now(),
        // so every download of this invoice carries the same date (Requirement 6.8).
        orderMeta.add(new Phrase("Invoice Date: " + DATE_FORMAT.format(order.getCreatedAt()), BODY_FONT));
        document.add(orderMeta);
    }

    private void addLineItems(Document document, Order order) throws DocumentException {
        PdfPTable table = new PdfPTable(new float[]{5f, 1f, 2f, 1.5f, 2f});
        table.setWidthPercentage(100f);
        table.setSpacingBefore(6f);

        addHeaderCell(table, "Description");
        addHeaderCell(table, "Qty");
        addHeaderCell(table, "Gross Amount (\u20B9)");
        addHeaderCell(table, "GST Rate (%)");
        addHeaderCell(table, "GST Amount (\u20B9)");

        for (OrderItem item : order.getItems()) {
            BigDecimal gross = item.getLineTotal();
            BigDecimal gst = lineGst(order, item);
            addBodyCell(table, item.getProductName() + " — " + item.getVariantLabel(), Element.ALIGN_LEFT);
            addBodyCell(table, String.valueOf(item.getQty()), Element.ALIGN_RIGHT);
            addBodyCell(table, gross.toPlainString(), Element.ALIGN_RIGHT);
            addBodyCell(table, item.getGstRatePercent().stripTrailingZeros().toPlainString(), Element.ALIGN_RIGHT);
            addBodyCell(table, gst.toPlainString(), Element.ALIGN_RIGHT);
        }

        document.add(table);
    }

    private void addTotals(Document document, Order order) throws DocumentException {
        BigDecimal gstTotal = invoiceGstTotal(order);

        PdfPTable totals = new PdfPTable(new float[]{7f, 3f});
        totals.setWidthPercentage(60f);
        totals.setHorizontalAlignment(Element.ALIGN_RIGHT);
        totals.setSpacingBefore(12f);

        addTotalsRow(totals, "Subtotal (incl. GST)", order.getSubtotal(), BODY_FONT);
        // Coupon discount as a negative line so the totals reconcile:
        // Subtotal − Coupon − Prepaid + COD = Invoice Total.
        if (order.getCouponDiscount() != null && order.getCouponDiscount().compareTo(BigDecimal.ZERO) > 0) {
            String label = order.getCouponCode() != null && !order.getCouponCode().isBlank()
                    ? "Coupon Discount (" + order.getCouponCode() + ")"
                    : "Coupon Discount";
            addTotalsRow(totals, label, order.getCouponDiscount().negate(), BODY_FONT);
        }
        if (order.getPrepaidDiscount() != null && order.getPrepaidDiscount().compareTo(BigDecimal.ZERO) > 0) {
            addTotalsRow(totals, "Prepaid Discount", order.getPrepaidDiscount().negate(), BODY_FONT);
        }
        if (order.getCodFee() != null && order.getCodFee().compareTo(BigDecimal.ZERO) > 0) {
            addTotalsRow(totals, "COD Fee", order.getCodFee(), BODY_FONT);
        }
        // GST breakout: a component of the total, not an addition onto it.
        addTotalsRow(totals, "GST included in total", gstTotal, BODY_FONT);
        addTotalsRow(totals, "Invoice Total", order.getTotal(), BOLD_BODY_FONT);

        document.add(totals);

        Paragraph note = new Paragraph(
                "All prices are inclusive of GST. GST shown is the tax component contained within the total.",
                FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 8));
        note.setSpacingBefore(10f);
        document.add(note);
    }

    /**
     * Per-line GST component on the line's discount-scaled gross, using the GST
     * rate recorded on the order line at creation and the same basis the pricing
     * engine used for the stored {@code gst_amount} (Requirements 6.1, 6.2).
     */
    BigDecimal lineGst(Order order, OrderItem item) {
        return PricingUtil.discountScaledLineGst(
                item.getLineTotal(),
                order.getSubtotal(),
                order.getCouponDiscount(),
                order.getPrepaidDiscount(),
                item.getGstRatePercent());
    }

    /**
     * Invoice GST total = sum of the per-line discount-scaled GST amounts plus the
     * COD-fee GST component, matching the stored {@code order.gst_amount}
     * (Requirement 6.2).
     */
    BigDecimal invoiceGstTotal(Order order) {
        BigDecimal gstTotal = order.getItems().stream()
                .map(item -> lineGst(order, item))
                .reduce(new BigDecimal("0.00"), BigDecimal::add);
        if (order.getCodFee() != null && order.getCodFee().compareTo(BigDecimal.ZERO) > 0) {
            gstTotal = gstTotal.add(PricingUtil.inclusiveGstComponent(
                    order.getCodFee(), pricingProperties.getGst().getDefaultRatePercent()));
        }
        return gstTotal.setScale(2, RoundingMode.HALF_UP);
    }

    private static void addHeaderCell(PdfPTable table, String text) {
        PdfPCell cell = new PdfPCell(new Phrase(text, HEADER_FONT));
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        cell.setPadding(5f);
        table.addCell(cell);
    }

    private static void addBodyCell(PdfPTable table, String text, int alignment) {
        PdfPCell cell = new PdfPCell(new Phrase(text, BODY_FONT));
        cell.setHorizontalAlignment(alignment);
        cell.setPadding(5f);
        table.addCell(cell);
    }

    private static void addTotalsRow(PdfPTable table, String label, BigDecimal amount, Font font) {
        PdfPCell labelCell = new PdfPCell(new Phrase(label, font));
        labelCell.setHorizontalAlignment(Element.ALIGN_LEFT);
        labelCell.setPadding(4f);
        table.addCell(labelCell);
        PdfPCell amountCell = new PdfPCell(new Phrase("\u20B9 " + amount.toPlainString(), font));
        amountCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        amountCell.setPadding(4f);
        table.addCell(amountCell);
    }
}
