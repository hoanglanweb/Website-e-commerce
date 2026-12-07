package com.example.electronics_store.Model;

public class CheckoutDTO {
    private String recipientName;
    private String recipientPhone;
    private String shippingAddress;
    private String note;
    private String paymentMethod = "COD";
    private Boolean applyVoucher = false;
    private String voucherCode;

    public String getRecipientName() { return recipientName; }
    public void setRecipientName(String recipientName) { this.recipientName = recipientName; }

    public String getRecipientPhone() { return recipientPhone; }
    public void setRecipientPhone(String recipientPhone) { this.recipientPhone = recipientPhone; }

    public String getShippingAddress() { return shippingAddress; }
    public void setShippingAddress(String shippingAddress) { this.shippingAddress = shippingAddress; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }

    public Boolean getApplyVoucher() { return applyVoucher; }
    public void setApplyVoucher(Boolean applyVoucher) { this.applyVoucher = applyVoucher; }

    public String getVoucherCode() { return voucherCode; }
    public void setVoucherCode(String voucherCode) { this.voucherCode = voucherCode; }
}