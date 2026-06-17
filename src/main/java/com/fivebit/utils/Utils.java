package com.fivebit.utils;

import com.alibaba.fastjson.JSONObject;
import org.springframework.stereotype.Repository;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 通用工具类：字符串校验、62 进制转换、URL 校验、JSON 响应构造等
 */
@Repository
public class Utils {

    /**
     * 检测 token 的 UUID 格式：xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx
     *
     * @param token 待校验 token
     * @return true=格式合法，false=格式不合法
     */
    public static Boolean checkTokenFormat(String token){
        Boolean status = true;
        if(token == null || token.isEmpty() == true || token.length() !=36 ){
            status = false;
        }else {
            status = token.matches("[a-zA-Z0-9]{8}-[a-zA-Z0-9]{4}-[a-zA-Z0-9]{4}-[a-zA-Z0-9]{4}-[a-zA-Z0-9]{12}");
        }
        Jlog.info("check token format:"+token+" and ret:"+status);
        return status;
    }

    /**
     * 规范化过期时间，取值范围 [1, 1800)
     *
     * @param expire_ts 过期时间（秒）
     * @return 合法返回原值，非法返回 APP_ERROR_STATUS
     */
    public static int formatExpiredTime(int expire_ts){
        int default_et = Constants.APP_ERROR_STATUS;
        if(expire_ts > 0 && expire_ts < default_et*2){
            return expire_ts;
        }
        return default_et;
    }

    public static String encodePassword(String password){
        return null;
    }
    /**
     * 生成 UUID token（标准 36 位含连字符）
     */
    public static String getNewToken(){
        return UUID.randomUUID().toString();
    }

    /**
     * 检测密码格式（当前恒为 true，仅为占位）
     */
    public static Boolean checkPasswordFormat(String password){
        return true;
    }

    /**
     * 构造标准 JSON 响应（带自定义 status/code/data）
     */
    public static String getRespons(int status,String code,Object data){
        JSONObject oper = new JSONObject();
        oper.put("status",status);
        oper.put("code",code);
        oper.put("data",data);
        return oper.toJSONString();
    }
    /**
     * 构造标准 JSON 响应（status=200）
     */
    public static String getRespons(String code,Object data){
        return Utils.getRespons(200,code,data);

    }
    /**
     * 构造标准 JSON 响应（status=200, code="0"）
     */
    public static String getRespons(Object data){
        return Utils.getRespons("0",data);

    }
    /**
     * 构造标准 JSON 响应（status=200, code="0", data=""）
     */
    public static String getRespons(){
        return Utils.getRespons("0","");

    }
    /**
     * 校验字符串非空且不超过指定长度
     *
     * @param st     待校验字符串
     * @param length 最大允许长度
     * @return true=合法，false=空或超长
     */
    public static Boolean checkString(String st,int length){
        if( null == st || st.isEmpty() == true || st.length() > length ){
            return false;
        }
        return true;
    }
    /**
     * 字符串替换（按位置替换指定长度的内容）
     *
     * @param src    源字符串
     * @param rep    替换内容
     * @param start  起始位置
     * @param length 被替换的长度
     * @return 替换后的字符串
     */
    public static String replaceString(String src,String rep,int start,int length){
        if(src.length()<start+length){
            Jlog.error("replace index error:src:"+src+" start:"+start+" length:"+length);
            return src;
        }
        char[] src_char = src.toCharArray();
        char[] rep_char = rep.toCharArray();
        int ret_char_len = src.length()-length+rep.length();
        char[] ret_char = new char[ret_char_len];
        int i = 0;
        for(i=0;i<start;i++){
            ret_char[i] = src_char[i];
        }
        for(i=0;i<rep.length();i++){
            ret_char[i+start] = rep_char[i];
        }
        for(i=0;i<src.length()-length-start;i++){
            ret_char[i+start+rep.length()] = src_char[i+start+length];
        }
        return String.valueOf(ret_char);
    }

    /**
     * 合并 Map（源 + List<Map> 展开）
     */
    public static Map<String,String> mergMap(Map<String,String> src,List<Map<String,String>> dest){
        if(src == null ){
            src = new HashMap<String,String>();
        }
        if(dest == null){
            return src;
        }
        for(Map<String,String> item:dest){
            for(Map.Entry<String,String> _set:item.entrySet()){
                src.put(_set.getKey(),_set.getValue());
            }
        }
        return src;

    }

    /**
     * 合并两个 Map
     */
    public static Map<String,String> mergMap(Map<String,String> src,Map<String,String> dest){
        if(src == null ){
            src = new HashMap<String,String>();
        }
        if(dest == null){
            return src;
        }
        for(Map.Entry<String,String> _set:dest.entrySet()){
            src.put(_set.getKey(),_set.getValue());
        }
        return src;

    }

    /**
     * Map 转 JSONObject
     */
    public static JSONObject map2Json(Map<String,String> srcmap){
        JSONObject json_map = new JSONObject();
        if(srcmap != null) {
            for (Map.Entry<String, String> entry : srcmap.entrySet()) {
                json_map.put(entry.getKey(), entry.getValue());
            }
        }
        return json_map;
    }

    /**
     * JSONObject 转 Map
     */
    public static Map<String,String> json2map(JSONObject srcjson){
        Map<String,String> map_json = new HashMap<>();
        if(srcjson != null){
            for(Map.Entry<String, Object> entry: srcjson.entrySet()) {
                map_json.put(entry.getKey(), entry.getValue().toString());
            }
        }
        return map_json;
    }

    /**
     * 生成无连字符的 UUID
     */
    public static String getUUID(){
        return UUID.randomUUID().toString().replace("-", "");
    }

    public static Boolean isPhone(String item){
        return true;
    }
    public static Boolean isEmail(String item){
        return true;
    }

    /**
     * 62 进制字符表（自定义乱序，非标准 0-9a-zA-Z 顺序）
     *
     * 使用自定义乱序表而非标准 Base62 顺序，增加短码不可猜测性。
     * 总长度 62 字符，覆盖 0-9, a-z, A-Z 全部字符。
     */
    private static final char[] h62_array = {
            'W', 'm', 'A', 'b', 'M', 'c', 'J', 'z', 'H', 'd',
            'U', '6', 'p', 'P', 'r', 'e', 'h', 'f', '7', 'K',
            'Q', 'C', 'i', '5', 'j', 'R', 'g', 'D', 'k', 'Z',
            'I', '8', 'n', '4', 'F', 'L', 'E', 'o', '9', 'X',
            'O', 'T', 's', 'B', '3', 't', 'V', 'S', 'u', 'Y',
            'N', '2', 'w', 'x', '1', 'y', 'a', '0', 'v', 'l',
            'G', 'q'
    };

    /**
     * Long 类型整数转 62 进制短码（核心编码算法）
     *
     * 算法：除 62 取余法，余数映射 h62_array 得到每一位。
     * 使用 Stack 逆序输出，保证高位在前。
     * 6 位 62 进制理论容量：62^6 ≈ 568 亿，远超使用需求。
     *
     * 示例：0 → "W", 61 → "q", 62 → "mW"
     *
     * @param number 全局唯一 ID（来自 Redis INCR）
     * @return 62 进制编码字符串（最短 1 位，最长 6 位）
     */
    public static String long2H62(long number) {
        Long rest = number;
        Stack<Character> stack = new Stack<>();
        StringBuilder result = new StringBuilder(6);
        do {
            stack.add(h62_array[new Long((rest - (rest / 62) * 62)).intValue()]);
            rest = rest / 62;
        } while (rest != 0);
        for (; !stack.isEmpty(); ) {
            result.append(stack.pop());
        }
        return result.toString();
    }
    /**
     * 校验 URL 是否为合法 HTTP 链接
     *
     * 使用正则匹配域名后缀（com/cn/net/tv/gov/org/biz/cc/uk/jp/edu 等）。
     * 注意：当前正则未严格校验协议头（http/https），仅匹配常见域名格式。
     *
     * @param url 待校验 URL
     * @return true=合法 HTTP URL，false=不合法
     */
    public static Boolean checkHttpUrl(String url){
        Pattern patternHttp = Pattern.compile("(?<!\\d)(?:(?:[\\w[.-://]]*\\.(com|cn|net|tv|gov|org|biz|cc|uk|jp|edu)+[^\\s|^\\u4e00-\\u9fa5]*))");
        Matcher matcher = patternHttp.matcher(url);
        if(matcher.find()){
            return true;
        }
        return false;
    }

}
