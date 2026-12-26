package com.seo.agent.enums;

public enum RankMove {
    /** 上个月不在前 10，这个月进入前 10。 */
    ENTERED,
    /** 上个月在前 10，这个月掉出前 10 或不再有排名。 */
    DROPPED,
    /** 两个月都在前 10，名次数字变小。 */
    UP,
    /** 两个月都在前 10，名次数字变大。 */
    DOWN,
    /** 两个月都在前 10，名次相同。 */
    UNCHANGED
}
