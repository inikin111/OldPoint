ipairs = table.ipairs
function require(name) end
function check(value, message) if not value then error(message) end end
local square = {}
lower = { name = "Lower", getSquare = function() return square end }
upper = { name = "Upper", getSquare = function() return square end }
active = true
OldPointBridge = { controllerItemMenuObjects = function(object)
    return { size = function() return active and 2 or 0 end,
             get = function(self, index) return index == 0 and lower or upper end }
end }
nativeCalls = 0
ViewpointInteract = {}
function ViewpointInteract.harvest(player, object)
    nativeCalls = nativeCalls + 1
    if broken and object == upper then return { why = "unavailable" } end
    ViewpointInteract.target = { object = object, square = square }
    ViewpointInteract.actions = {{ enabled = true, name = object.name }}
    return { title = object.name, labels = {"Use"}, enabled = {true}, deliberate = {false},
             tips = {object}, icons = {}, seen = 1 }
end
function ViewpointInteract.run(player, index, side)
    executed = ViewpointInteract.target.object
    executedSide = side
    if runBroken then error("failed action") end
end
