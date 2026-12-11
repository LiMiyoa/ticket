-- 活动名额预扣
-- KEYS[1] = activity:stock:{activityId}
-- ARGV[1] = 扣减数量
-- 返回：-1 缓存不存在（放行给数据库兜底）；0 名额不足；>0 扣减后的剩余名额
local key = KEYS[1]
local qty = tonumber(ARGV[1])

local stock = redis.call('GET', key)
if not stock then
    return -1
end

if tonumber(stock) < qty then
    return 0
end

return redis.call('DECRBY', key, qty)
