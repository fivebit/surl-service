package com.fivebit.entity;

import java.io.Serializable;

/**
 * 短链接数据实体，对应数据库表 shorturl.urls
 *
 * 字段映射：
 * <ul>
 *   <li>id — 自增主键</li>
 *   <li>code — 6 位唯一短码（UNIQUE 索引）</li>
 *   <li>orgUrl — 原始长 URL</li>
 *   <li>createTime — 创建时间</li>
 *   <li>updateTime — 更新时间</li>
 *   <li>status — 状态：OK(正常) / click(已被点击过)</li>
 *   <li>frequency — 点击计数（数据库默认 0）</li>
 * </ul>
 */
public class UrlsEntity implements Serializable {

    private static final long serialVersionUID = -8039686696076337054L;
    private Integer id;
    private String code;
    private String orgUrl;
    private String createTime;
    private String updateTime;
    private String status;

    public static long getSerialVersionUID() {
        return serialVersionUID;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getOrgUrl() {
        return orgUrl;
    }

    public void setOrgUrl(String orgUrl) {
        this.orgUrl = orgUrl;
    }

    public String getCreateTime() {
        return createTime;
    }

    public void setCreateTime(String createTime) {
        this.createTime = createTime;
    }

    public String getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(String updateTime) {
        this.updateTime = updateTime;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    @Override
    public String toString() {
        return "UrlsEntity{" +
                "id=" + id +
                ", code='" + code + ''' +
                ", orgUrl='" + orgUrl + ''' +
                ", createTime='" + createTime + ''' +
                ", updateTime='" + updateTime + ''' +
                ", status='" + status + ''' +
                '}';
    }
}
