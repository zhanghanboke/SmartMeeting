package com.wbu.smartmeeting.model;

import com.wbu.smartmeeting.model.enums.MemberType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 会员充值订单（表 {@code t_recharge_order}）。
 *
 * <p>{@code beforeEndTime} / {@code afterStartTime} / {@code afterEndTime} 用于审计「顺延」与「重新起算」。</p>
 */
public class RechargeOrder {

    private Long id;
    private String orderNo;
    private Long userId;
    private String memberName;
    private MemberType memberType;
    private String memberTypeName;
    private Integer durationDays;
    private BigDecimal amount;
    private String payMethod;
    private String payStatus = "PAID";
    private LocalDateTime beforeEndTime;
    private LocalDateTime afterStartTime;
    private LocalDateTime afterEndTime;
    private LocalDateTime createTime;
    private LocalDateTime payTime;

    public RechargeOrder() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(String orderNo) {
        this.orderNo = orderNo;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getMemberName() {
        return memberName;
    }

    public void setMemberName(String memberName) {
        this.memberName = memberName;
    }

    public MemberType getMemberType() {
        return memberType;
    }

    public void setMemberType(MemberType memberType) {
        this.memberType = memberType;
    }

    public String getMemberTypeName() {
        return memberTypeName;
    }

    public void setMemberTypeName(String memberTypeName) {
        this.memberTypeName = memberTypeName;
    }

    public Integer getDurationDays() {
        return durationDays;
    }

    public void setDurationDays(Integer durationDays) {
        this.durationDays = durationDays;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getPayMethod() {
        return payMethod;
    }

    public void setPayMethod(String payMethod) {
        this.payMethod = payMethod;
    }

    public String getPayStatus() {
        return payStatus;
    }

    public void setPayStatus(String payStatus) {
        this.payStatus = payStatus;
    }

    public LocalDateTime getBeforeEndTime() {
        return beforeEndTime;
    }

    public void setBeforeEndTime(LocalDateTime beforeEndTime) {
        this.beforeEndTime = beforeEndTime;
    }

    public LocalDateTime getAfterStartTime() {
        return afterStartTime;
    }

    public void setAfterStartTime(LocalDateTime afterStartTime) {
        this.afterStartTime = afterStartTime;
    }

    public LocalDateTime getAfterEndTime() {
        return afterEndTime;
    }

    public void setAfterEndTime(LocalDateTime afterEndTime) {
        this.afterEndTime = afterEndTime;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getPayTime() {
        return payTime;
    }

    public void setPayTime(LocalDateTime payTime) {
        this.payTime = payTime;
    }

    /** 支付方式中文显示（支付宝（模拟）/ 微信支付（模拟））。 */
    public String getPayMethodLabel() {
        if ("ALIPAY_SIM".equals(payMethod)) {
            return "支付宝（模拟）";
        }
        if ("WECHAT_SIM".equals(payMethod)) {
            return "微信支付（模拟）";
        }
        return payMethod == null ? "" : payMethod;
    }

    @Override
    public String toString() {
        return "RechargeOrder{orderNo='" + orderNo + "', userId=" + userId + ", memberType=" + memberType
                + ", amount=" + amount + ", afterEndTime=" + afterEndTime + "}";
    }
}
