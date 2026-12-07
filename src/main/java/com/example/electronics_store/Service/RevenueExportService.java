package com.example.electronics_store.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import com.example.electronics_store.Model.Order;
import com.example.electronics_store.Repository.OrderRepository;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

@Service
public class RevenueExportService {

    private final OrderRepository orderRepository;

    public RevenueExportService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    public byte[] exportRevenuePdf(String period) {
        LocalDate today = LocalDate.now();
        String normalizedPeriod = period != null ? period.trim().toUpperCase() : "MONTH";
        String periodTitle = resolvePeriodTitle(normalizedPeriod, today);
        List<Order> periodOrders = getOrdersForPeriod(normalizedPeriod, today);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 28, 28, 32, 32);
            PdfWriter.getInstance(document, out);
            document.open();

            BaseFont baseFont = BaseFont.createFont(
                    "C:/Windows/Fonts/arial.ttf", BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            BaseFont baseBoldFont = BaseFont.createFont(
                    "C:/Windows/Fonts/arialbd.ttf", BaseFont.IDENTITY_H, BaseFont.EMBEDDED);

            Font titleFont = new Font(baseBoldFont, 15, Font.NORMAL, new Color(30, 58, 138));
            Font subFont = new Font(baseFont, 10, Font.NORMAL, new Color(113, 113, 122));
            Font headerFont = new Font(baseBoldFont, 9.5f, Font.NORMAL, Color.WHITE);
            Font cellFont = new Font(baseFont, 9.5f, Font.NORMAL, new Color(24, 24, 27));
            Font boldCellFont = new Font(baseBoldFont, 9.5f, Font.NORMAL, new Color(24, 24, 27));
            Font totalFont = new Font(baseBoldFont, 10, Font.NORMAL, new Color(30, 58, 138));

            Paragraph title = new Paragraph(
                    "BÁO CÁO DOANH THU ELECTRONICS STORE - " + periodTitle, titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(4f);
            document.add(title);

            Paragraph subTitle = new Paragraph(
                    "Ngày xuất báo cáo: " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
                            + "  |  Số đơn hợp lệ: " + periodOrders.size(),
                    subFont);
            subTitle.setAlignment(Element.ALIGN_CENTER);
            subTitle.setSpacingAfter(14f);
            document.add(subTitle);

            PdfPTable table = new PdfPTable(7);
            table.setWidthPercentage(100);
            table.setWidths(new float[] { 6f, 15f, 22f, 14f, 16f, 12f, 15f });

            String[] headers = { "STT", "Mã đơn", "Khách hàng", "SĐT", "Ngày đặt", "Trạng thái", "Doanh thu" };
            Color headerBg = new Color(37, 99, 235);

            for (String h : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(h, headerFont));
                cell.setBackgroundColor(headerBg);
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
                cell.setPadding(7f);
                cell.setBorderColor(new Color(212, 212, 216));
                table.addCell(cell);
            }

            DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
            NumberFormat vndFormat = NumberFormat.getInstance(Locale.of("vi", "VN"));
            int stt = 1;
            BigDecimal grandTotal = BigDecimal.ZERO;

            for (int i = 0; i < periodOrders.size(); i++) {
                Order o = periodOrders.get(i);
                Color rowBg = (i % 2 == 1) ? new Color(250, 250, 250) : Color.WHITE;

                String code = o.getOrderCode() != null ? o.getOrderCode() : ("ORD-" + o.getId());
                String name = o.getRecipientName() != null ? o.getRecipientName() : "";
                String phone = o.getRecipientPhone() != null ? o.getRecipientPhone() : "";
                String dateStr = o.getCreatedAt() != null ? o.getCreatedAt().format(dtf) : "";
                String status = o.getOrderStatus() != null ? o.getOrderStatus().toString() : "PENDING";
                BigDecimal amount = o.getTotalAmount() != null ? o.getTotalAmount() : BigDecimal.ZERO;
                grandTotal = grandTotal.add(amount);

                table.addCell(buildPdfCell(String.valueOf(stt++), cellFont, Element.ALIGN_CENTER, rowBg));
                table.addCell(buildPdfCell(code, boldCellFont, Element.ALIGN_LEFT, rowBg));
                table.addCell(buildPdfCell(name, cellFont, Element.ALIGN_LEFT, rowBg));
                table.addCell(buildPdfCell(phone, cellFont, Element.ALIGN_CENTER, rowBg));
                table.addCell(buildPdfCell(dateStr, cellFont, Element.ALIGN_CENTER, rowBg));
                table.addCell(buildPdfCell(status, cellFont, Element.ALIGN_CENTER, rowBg));
                table.addCell(buildPdfCell(vndFormat.format(amount.longValue()) + "đ", boldCellFont, Element.ALIGN_RIGHT, rowBg));
            }

            Color totalBg = new Color(244, 244, 245);
            PdfPCell totalLabelCell = new PdfPCell(new Phrase("TỔNG DOANH THU:", totalFont));
            totalLabelCell.setColspan(6);
            totalLabelCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            totalLabelCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            totalLabelCell.setBackgroundColor(totalBg);
            totalLabelCell.setPadding(8f);
            totalLabelCell.setBorderColor(new Color(212, 212, 216));
            table.addCell(totalLabelCell);

            PdfPCell totalValCell = new PdfPCell(new Phrase(vndFormat.format(grandTotal.longValue()) + "đ", totalFont));
            totalValCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            totalValCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            totalValCell.setBackgroundColor(totalBg);
            totalValCell.setPadding(8f);
            totalValCell.setBorderColor(new Color(212, 212, 216));
            table.addCell(totalValCell);

            document.add(table);
            document.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Không thể tạo file PDF doanh thu", e);
        }
    }

    public byte[] exportRevenueExcel(String period) {
        LocalDate today = LocalDate.now();
        String normalizedPeriod = period != null ? period.trim().toUpperCase() : "MONTH";
        String periodTitle = resolvePeriodTitle(normalizedPeriod, today);
        List<Order> periodOrders = getOrdersForPeriod(normalizedPeriod, today);

        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Doanh thu");
            DataFormat dataFormat = workbook.createDataFormat();

            org.apache.poi.ss.usermodel.Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            titleFont.setColor(IndexedColors.DARK_BLUE.getIndex());

            CellStyle titleStyle = workbook.createCellStyle();
            titleStyle.setFont(titleFont);
            titleStyle.setAlignment(HorizontalAlignment.CENTER);

            org.apache.poi.ss.usermodel.Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());

            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.ROYAL_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            setThinBorder(headerStyle);

            CellStyle cellStyle = workbook.createCellStyle();
            cellStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            setThinBorder(cellStyle);

            CellStyle moneyStyle = workbook.createCellStyle();
            moneyStyle.cloneStyleFrom(cellStyle);
            moneyStyle.setAlignment(HorizontalAlignment.RIGHT);
            moneyStyle.setDataFormat(dataFormat.getFormat("#,##0 \"đ\""));

            org.apache.poi.ss.usermodel.Font totalFont = workbook.createFont();
            totalFont.setBold(true);
            totalFont.setColor(IndexedColors.DARK_BLUE.getIndex());

            CellStyle totalLabelStyle = workbook.createCellStyle();
            totalLabelStyle.setFont(totalFont);
            totalLabelStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            totalLabelStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            totalLabelStyle.setAlignment(HorizontalAlignment.RIGHT);
            setThinBorder(totalLabelStyle);

            CellStyle totalMoneyStyle = workbook.createCellStyle();
            totalMoneyStyle.cloneStyleFrom(totalLabelStyle);
            totalMoneyStyle.setDataFormat(dataFormat.getFormat("#,##0 \"đ\""));

            Row titleRow = sheet.createRow(0);
            titleRow.setHeightInPoints(28);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue("BÁO CÁO DOANH THU ELECTRONICS STORE - " + periodTitle);
            titleCell.setCellStyle(titleStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 6));

            Row subRow = sheet.createRow(1);
            subRow.createCell(0).setCellValue("Ngày xuất báo cáo: " +
                    LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));

            String[] headers = {"STT", "Mã đơn", "Khách hàng", "Số điện thoại", "Ngày đặt", "Trạng thái", "Doanh thu"};
            Row headerRow = sheet.createRow(3);
            headerRow.setHeightInPoints(24);
            for (int i = 0; i < headers.length; i++) {
                Cell c = headerRow.createCell(i);
                c.setCellValue(headers[i]);
                c.setCellStyle(headerStyle);
            }

            DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
            int rowIdx = 4;
            int stt = 1;
            BigDecimal grandTotal = BigDecimal.ZERO;

            for (Order o : periodOrders) {
                Row row = sheet.createRow(rowIdx++);
                row.setHeightInPoints(20);

                String code = o.getOrderCode() != null ? o.getOrderCode() : ("ORD-" + o.getId());
                String dateStr = o.getCreatedAt() != null ? o.getCreatedAt().format(dtf) : "";
                String status = o.getOrderStatus() != null ? o.getOrderStatus().toString() : "PENDING";
                BigDecimal amount = o.getTotalAmount() != null ? o.getTotalAmount() : BigDecimal.ZERO;
                grandTotal = grandTotal.add(amount);

                createExcelCell(row, 0, stt++, cellStyle);
                createExcelCell(row, 1, code, cellStyle);
                createExcelCell(row, 2, o.getRecipientName() != null ? o.getRecipientName() : "", cellStyle);
                createExcelCell(row, 3, o.getRecipientPhone() != null ? o.getRecipientPhone() : "", cellStyle);
                createExcelCell(row, 4, dateStr, cellStyle);
                createExcelCell(row, 5, status, cellStyle);

                Cell moneyCell = row.createCell(6);
                moneyCell.setCellValue(amount.doubleValue());
                moneyCell.setCellStyle(moneyStyle);
            }

            Row totalRow = sheet.createRow(rowIdx);
            totalRow.setHeightInPoints(24);
            for (int i = 0; i < 6; i++) {
                Cell c = totalRow.createCell(i);
                c.setCellStyle(totalLabelStyle);
                if (i == 5) c.setCellValue("TỔNG DOANH THU:");
            }
            sheet.addMergedRegion(new CellRangeAddress(rowIdx, rowIdx, 0, 5));

            Cell totalValCell = totalRow.createCell(6);
            totalValCell.setCellValue(grandTotal.doubleValue());
            totalValCell.setCellStyle(totalMoneyStyle);

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
                sheet.setColumnWidth(i, sheet.getColumnWidth(i) + 1024);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Không thể tạo file Excel doanh thu", e);
        }
    }

    private List<Order> getOrdersForPeriod(String normalizedPeriod, LocalDate today) {
        LocalDateTime fromDate = resolveStartDate(normalizedPeriod, today);
        return orderRepository.findAll().stream()
                .filter(o -> o.getOrderStatus() == null
                        || !"CANCELLED".equalsIgnoreCase(o.getOrderStatus().toString().trim()))
                .filter(o -> o.getCreatedAt() != null && !o.getCreatedAt().isBefore(fromDate))
                .sorted(Comparator.comparing(Order::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private PdfPCell buildPdfCell(String text, Font font, int align, Color bg) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setBackgroundColor(bg);
        cell.setPadding(6f);
        cell.setBorderColor(new Color(228, 228, 231));
        return cell;
    }

    private LocalDateTime resolveStartDate(String normalizedPeriod, LocalDate today) {
        return switch (normalizedPeriod) {
            case "DAY" -> today.atStartOfDay();
            case "WEEK" -> today.with(DayOfWeek.MONDAY).atStartOfDay();
            case "QUARTER" -> {
                int firstMonth = ((today.getMonthValue() - 1) / 3) * 3 + 1;
                yield LocalDate.of(today.getYear(), firstMonth, 1).atStartOfDay();
            }
            case "YEAR" -> LocalDate.of(today.getYear(), 1, 1).atStartOfDay();
            default -> today.withDayOfMonth(1).atStartOfDay();
        };
    }

    private String resolvePeriodTitle(String normalizedPeriod, LocalDate today) {
        return switch (normalizedPeriod) {
            case "DAY" -> "HÔM NAY (" + today + ")";
            case "WEEK" -> "TUẦN NÀY";
            case "QUARTER" -> "QUÝ NÀY";
            case "YEAR" -> "NĂM " + today.getYear();
            default -> "THÁNG " + today.getMonthValue() + "/" + today.getYear();
        };
    }

    private void createExcelCell(Row row, int col, Object value, CellStyle style) {
        Cell cell = row.createCell(col);
        if (value instanceof Number num) {
            cell.setCellValue(num.doubleValue());
        } else {
            cell.setCellValue(value != null ? value.toString() : "");
        }
        cell.setCellStyle(style);
    }

    private void setThinBorder(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }
}