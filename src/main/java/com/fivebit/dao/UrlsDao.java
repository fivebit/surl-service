package com.fivebit.dao;

import com.fivebit.entity.UrlsEntity;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 短链接数据访问层（MyBatis Mapper）
 *
 * 提供短链接的 CRUD 操作，对应 Mapper XML：src/main/resources/mapper/UrlsDao.xml
 */
@Component
public interface UrlsDao {

    /** 根据短码查询 URL 信息 */
    public UrlsEntity getUrlInfoByCode(@Param("code") String code);

    /** 批量插入短链接记录（UPSERT，code 冲突时更新） */
    public Boolean createUrlsInfoBatch(@Param("items") List<UrlsEntity> items);

    /** 更新短码状态为 'click'，同时 frequency 递增 */
    public Boolean updateUrlStatus(@Param("code") String code, @Param("status") String status);

    /** 查询短码的点击次数 */
    public Integer getClickTimes(@Param("code") String code);
}
