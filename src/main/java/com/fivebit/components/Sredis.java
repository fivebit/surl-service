package com.fivebit.components;

import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import redis.clients.jedis.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Redis 客户端封装（Jedis 连接池）
 *
 * 提供两种连接模式：
 * <ul>
 *   <li>单机模式 — createJedisPool()，标准 JedisPool</li>
 *   <li>哨兵模式 — createSentinelPool()，JedisSentinelPool</li>
 * </ul>
 * 所有 Redis key 统一添加 prefix 前缀，避免与其它服务 key 冲突。
 * 连接池核心参数：maxTotal=1024, maxWaitMillis=1000, maxIdle=10, testOnBorrow=true
 */
@Component
@ConfigurationProperties(prefix = "spring.redis")
public class Sredis {
    @Autowired
    Slog log;

    private JedisPool pool = null;
    private JedisSentinelPool spool = null;
    private String host;
    private Integer port;
    private Integer timeout;
    private String password;
    /** Redis key 统一前缀，避免跨服务 key 冲突 */
    private String prefix="sredis";

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public Integer getPort() {
        return port;
    }

    public void setPort(Integer port) {
        this.port = port;
    }

    public Integer getTimeout() {
        return timeout;
    }

    public void setTimeout(Integer timeout) {
        this.timeout = timeout;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public Sredis(){
    }
    public Sredis(String host,int port,int timeout,String prefix){
        this.host = host;
        this.port = port;
        this.timeout = timeout;
        this.prefix = prefix;
    }
    public Sredis(String host,int port,int timeout){
        this(host,port,timeout,"sredis");
    }

    /**
     * 初始化 Jedis 单机连接池
     *
     * 配置参数：
     * maxTotal=1024, maxWaitMillis=1000ms, maxIdle=10, minIdle=1
     * testOnBorrow=true, testOnReturn=true, blockWhenExhausted=true
     */
    private void createJedisPool() {
        JedisPoolConfig config = new  JedisPoolConfig();
        config.setMaxTotal(1024);
        config.setMaxWaitMillis(1000);
        config.setMaxIdle(10);
        config.setBlockWhenExhausted(true);
        config.setMinIdle(1);
        config.setTestOnBorrow(true);
        config.setTestWhileIdle(false);
        config.setTestOnReturn(true);
        pool = new JedisPool(config, host, port,timeout,password);
        log.info("create jedis pool:"+host+" "+port);
    }
    /**
     * 初始化 Jedis 哨兵模式连接池
     */
    private void createSentinelPool() {
        GenericObjectPoolConfig config = new GenericObjectPoolConfig();
        config.setMaxTotal(1024);
        config.setMaxWaitMillis(1000);
        config.setMaxIdle(10);
        config.setBlockWhenExhausted(true);
        Set<String> sentinels = new HashSet<String>();
        sentinels.add(host+":"+port);
        spool = new JedisSentinelPool("mymaster",sentinels,config,timeout);
        log.info("create jedis sentinel pool:"+spool.toString());
    }

    /**
     * 同步初始化单机连接池（线程安全）
     */
    private synchronized void poolInit() {
        if (pool == null){
            createJedisPool();
        }
    }
    /**
     * 同步初始化哨兵连接池（线程安全）
     */
    private synchronized void spoolInit() {
        if (spool == null){
            createSentinelPool();
        }
    }

    /**
     * 从单机连接池获取一个 Jedis 实例
     *
     * @return Jedis 实例
     */
    public Jedis getJedis() {
        if (pool == null)
            poolInit();
        Jedis tmp = pool.getResource();
        int pactive = pool.getNumActive();
        int idel = pool.getNumIdle();
        int waiters = pool.getNumWaiters();
        log.debug("get jedis:active:"+pactive+" idel:"+idel+" waiters:"+waiters);
        return tmp;
    }
    /**
     * 从哨兵连接池获取一个 Jedis 实例
     */
    public Jedis getJedisByS() {
        if (spool == null)
            spoolInit();
        Jedis tmp = spool.getResource();
        HostAndPort hp = spool.getCurrentHostMaster();
        int port = hp.getPort();
        String host = hp.getHost();
        int pactive = spool.getNumActive();
        int idel = spool.getNumIdle();
        int waiters = spool.getNumWaiters();
        log.debug("get jedis by sentinel:active:"+pactive+" idel:"+idel+" waiters:"+waiters
                +" port"+port+" host:"+host);
        return tmp;
    }

    public void returnRes(Jedis jedis) {
        returnRes(jedis,false);
    }
    /**
     * 归还 Jedis 连接
     *
     * @param jedis Jedis 实例
     * @param connectionBroken true=连接异常需销毁，false=正常归还
     */
    public void returnRes(Jedis jedis,Boolean connectionBroken) {
        if(jedis != null){
            try{
                if(connectionBroken == true){
                    pool.returnBrokenResource(jedis);
                }else{
                    pool.returnResource(jedis);
                }
            }catch(Exception ee){
                log.error("return res error:"+ee.getMessage());
            }
        }
    }
    /**
     * 归还哨兵模式 Jedis 连接
     */
    public void returnResByS(Jedis jedis) {
        if(jedis != null){
            spool.returnResource(jedis);
        }
    }
    /**
     * 设置字符串缓存（带过期时间，使用 NX 模式避免覆盖已有值）
     *
     * key 统一添加 prefix 前缀。使用 SET NX EX 原子操作：
     * NX — 仅当 key 不存在时设置
     * EX — 过期时间单位：秒
     *
     * @param key   缓存 key
     * @param value 缓存 value
     * @param time  过期时间（秒）
     */
    public void addString(String key ,String value,long time) {
        Jedis redisClient = null;
        try {
            redisClient = getJedis();
            value = isNullOrEmpty(value) ? "" : value;
            redisClient.set(prefix+"::"+key, value,"NX","EX",time);
        } catch (Exception e) {
            log.error("add string error:"+e.getMessage());
        } finally {
            returnRes(redisClient);
        }
    }
    /**
     * 设置字符串缓存（不过期）
     */
    public void addString(String key ,String value) {
        Jedis redisClient = null;
        try {
            redisClient = getJedis();
            value = isNullOrEmpty(value) ? "" : value;
            redisClient.set(prefix+"::"+key, value);
        } catch (Exception e) {
            log.error("add string error:"+e.getMessage());
        } finally {
            returnRes(redisClient);
        }
    }
    /**
     * 获取字符串缓存
     *
     * @param key 缓存 key（自动加 prefix）
     * @return value，未找到返回 null
     */
    public String getString(String key){
        Jedis redisClient = null;
        try {
            redisClient = getJedis();
            return redisClient.get(prefix+"::"+key);
        } catch (Exception e) {
            log.error("get string error:"+e.getMessage());
        }  finally {
            returnRes(redisClient);
        }
        return null;
    }
    /**
     * 原子递增（发号器）
     *
     * 使用 Redis INCRBY 命令，步长为 1。
     * 用于短链 ID 的全局唯一生成。
     *
     * @param key 计数器 key（自动加 prefix）
     * @return 递增后的值
     */
    public Long getAndIncr(String key){
        Jedis redisClient = null;
        try {
            redisClient = getJedis();
            return redisClient.incrBy(prefix+"::"+key,1);
        } catch (Exception e) {
            log.error("incrby string error:"+e.getMessage());
        }  finally {
            returnRes(redisClient);
        }
        return null;
    }
    /**
     * 设置 Hash 字段值
     */
    public void setDataToRedis(String key, String field, String value) {
        Jedis redisClient = null;
        try {
            redisClient = getJedis();
            redisClient.hset(prefix+"::"+key, field, value);
        } catch (Exception e) {
            log.error("set data to redis error:"+e.getMessage());
        } finally {
            returnRes(redisClient);
        }
    }
    /**
     * 获取整个 Hash
     */
    public Map<String, String> getMapData(String key) {
        Map<String, String> dataMap = null;
        Jedis redisClient = null;
        try {
            redisClient = getJedis();
            dataMap = redisClient.hgetAll(prefix+"::"+key);
        } catch (Exception e) {
            log.error("get map data error:"+e.getMessage());
        } finally {
            returnRes(redisClient);
        }
        return dataMap;
    }
    /**
     * 删除 key
     */
    public long deleteData(String key) {
        long result = 0;
        Jedis redisClient = null;
        try {
            redisClient = getJedis();
            result = redisClient.del(prefix+"::"+key);
        } catch (Exception e) {
            log.error("delete data error:"+e.getMessage());
        } finally {
            returnRes(redisClient);
        }
        return result;
    }
    /**
     * 获取 Hash 中指定字段的值
     *
     * 注意：此方法未使用 prefix 前缀，与其它方法行为不一致。
     * 调用方需自行保证 key 不跨服务冲突。
     */
    public String getData(String key, String field) {
        String data = null;
        Jedis redisClient = null;
        try {
            redisClient = getJedis();
            data = redisClient.hget(key, field);
        } catch (Exception e) {
            log.error("get data error:"+e.getMessage());
        } finally {
            returnRes(redisClient);
        }
        return data;
    }
    /**
     * 判断对象是否为 null / 空字符串 / 空集合 / 空 Map / 空数组
     */
    public boolean isNullOrEmpty(Object obj) {
        if (obj == null)
            return true;

        if (obj instanceof CharSequence)
            return ((CharSequence) obj).length() == 0;

        if (obj instanceof Collection)
            return ((Collection) obj).isEmpty();

        if (obj instanceof Map)
            return ((Map) obj).isEmpty();

        if (obj instanceof Object[]) {
            Object[] object = (Object[]) obj;
            if (object.length == 0) {
                return true;
            }
            boolean empty = true;
            for (int i = 0; i < object.length; i++) {
                if (!isNullOrEmpty(object[i])) {
                    empty = false;
                    break;
                }
            }
            return empty;
        }
        return false;
    }
    /**
     * 反序列化字节数组为 Java 对象
     */
    public Object unserialize( byte[] bytes) {
        ByteArrayInputStream bais = null;
        try {
            bais = new ByteArrayInputStream(bytes);
            ObjectInputStream ois = new ObjectInputStream(bais);
            return ois.readObject();
        } catch (Exception e) {
        }
        return null;
    }
    /**
     * 序列化 Java 对象为字节数组
     */
    public byte[] serialize(Object object) {
        ObjectOutputStream oos = null;
        ByteArrayOutputStream baos = null;
        try {
            baos = new ByteArrayOutputStream();
            oos = new ObjectOutputStream(baos);
            oos.writeObject(object);
            byte[] bytes = baos.toByteArray();
            return bytes;
        } catch (Exception e) {
        }
        return null;
    }
}
