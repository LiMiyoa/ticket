-- 活动名额回补（事务失败 / 取消报名）
-- KEYS[1] = activity:stock:{activityId}
-- ARGV[1] = 回补数量
-- 返回：-1 缓存不存在（无需回补）；否则为回补后的剩余名额
local key = KEYS[1]
local qty = tonumber(ARGV[1])

if redis.call('EXISTS', key) == 0 then
    return -1
end

return redis.call('INCRBY', key, qty)
