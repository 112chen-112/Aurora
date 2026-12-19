local key = KEYS[1]
for i = 1,#ARGV - 1 do
    redis.call('BF.ADD',key,ARGV[i])
end
local et = ARGV[#ARGV]
redis.call('EXPIRE',key,et)
return 0
