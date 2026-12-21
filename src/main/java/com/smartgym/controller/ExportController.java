package com.smartgym.controller;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.smartgym.model.Payment;
import com.smartgym.repository.PaymentRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayOutputStream;
import java.util.List;

@RestController
@RequestMapping("/api/reports/export")
public class ExportController {
    private final PaymentRepository payments;

    public ExportController(PaymentRepository payments) {
        this.payments = payments;
    }

    @GetMapping(value = "/payments.xlsx", produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    public ResponseEntity<byte[]> paymentsExcel() throws Exception {
        List<Payment> rows = payments.findAll();
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Payments");
            Row header = sheet.createRow(0);
            String[] columns = {"Date", "Member", "Amount", "Status", "Method", "Receipt"};
            for (int i = 0; i < columns.length; i++) header.createCell(i).setCellValue(columns[i]);
            int r = 1;
            for (Payment p : rows) {
                Row row = sheet.createRow(r++);
                row.createCell(0).setCellValue(p.paidDate != null ? p.paidDate.toString() : p.createdDate.toString());
                row.createCell(1).setCellValue(p.memberName);
                row.createCell(2).setCellValue(p.amount != null ? p.amount.doubleValue() : 0);
                row.createCell(3).setCellValue(p.status);
                row.createCell(4).setCellValue(p.method);
                row.createCell(5).setCellValue(p.receiptNo);
            }
            workbook.write(out);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=payments.xlsx")
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(out.toByteArray());
        }
    }

    @GetMapping(value = "/payments.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> paymentsPdf() throws Exception {
        List<Payment> rows = payments.findAll();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document();
        PdfWriter.getInstance(document, out);
        document.open();
        document.add(new Paragraph("Smart Gym - Payments"));
        PdfPTable table = new PdfPTable(5);
        table.setWidthPercentage(100);
        for (String title : new String[]{"Date", "Member", "Amount", "Status", "Method"}) {
            PdfPCell cell = new PdfPCell(new Phrase(title));
            cell.setHorizontalAlignment(Element.ALIGN_CENTER);
            table.addCell(cell);
        }
        for (Payment p : rows) {
            table.addCell(p.paidDate != null ? p.paidDate.toString() : p.createdDate.toString());
            table.addCell(p.memberName);
            table.addCell(p.amount != null ? p.amount.toPlainString() : "0");
            table.addCell(p.status);
            table.addCell(p.method);
        }
        document.add(table);
        document.close();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=payments.pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(out.toByteArray());
    }
}
