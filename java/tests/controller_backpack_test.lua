local function container()
    local rows = {}
    local list = {size=function() return #rows end, get=function(_,i) return rows[i+1] end,
        indexOf=function(_,item) for i,v in ipairs(rows) do if v==item then return i-1 end end return -1 end}
    return {rows=rows, getItems=function() return list end, isInside=function() return false end,
        hasRoomFor=function() return true end, isItemAllowed=function() return true end}
end
local body, bag, cupboard, drawer = container(), container(), container(), container()
local function item(c)
    local it = {getContainer=function() return c end, isFavorite=function() return false end,
        isHidden=function() return false end, isEquipped=function() return false end}
    c.rows[#c.rows+1]=it
    return it
end
local book, pen = item(bag), item(drawer)
OldPointBridge.bindBackpack = function() end
local active = body
OldPointBridge.updateCarriedBags = function(_, cycle)
    if cycle then active = active == body and bag or body end
    return active
end
OldPointBridge.selectedBackpackItem = function() return book end
local backpack = {getInventory=function() return bag end}
function instanceof(o,t) return o == backpack end
function getSpecificPlayer()
    return {getInventory=function() return body end, getWornItems=function()
        return {size=function() return 1 end,getItemByIndex=function() return backpack end} end,
        getPrimaryHandItem=function() end,getSecondaryHandItem=function() end}
end
luautils = {walkToContainer=function() return true end}
local moved, destination, batch
function getPlayerInventory()
    return {inventoryPane={transferItemsByWeight=function(_,items,to) moved,destination,batch=items[1],to,items end}}
end
OldPointBackpackInput("cycle")
OldPointBackpackInput("take",pen,drawer)
check(moved==pen and destination==bag,"taking must use the selected backpack")
local second = item(bag)
local protected = item(bag)
protected.isFavorite = function() return true end
OldPointBackpackInput("putAll",nil,cupboard)
check(#batch == 2 and batch[2] == second and destination == cupboard,"transfer all skips protected items")
OldPointBackpackInput("put",nil,cupboard)
check(moved==book and destination==cupboard,"deposit must use selected world container")
OldPointBackpackInput("put",nil,drawer)
check(moved==book and destination==drawer,"changing world group must change the deposit destination")
OldPointBackpackInput("cycle")
OldPointBackpackInput("take",pen,drawer)
check(moved==pen and destination==body,"cycling must return to main inventory")
