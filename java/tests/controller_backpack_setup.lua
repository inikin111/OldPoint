ipairs = table.ipairs
function require() end
ISPanel = {derive = function() return {} end}
Events = {OnTick = {Add = function() end}}
OldPointBridge = {backpackMenuShown = function() return true end}
function check(ok, message) if not ok then error(message) end end
