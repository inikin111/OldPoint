-- Keep VP's native callbacks, localization, requirements and tooltips for each object.
require "Viewpoint_Interact"

local nativeHarvest = ViewpointInteract.harvest
local nativeRun = ViewpointInteract.run

function ViewpointInteract.harvest(player, object)
    local candidates = OldPointBridge and OldPointBridge.controllerItemMenuObjects(object)
    if not candidates or candidates:size() < 2 then return nativeHarvest(player, object) end

    local savedActions, savedTarget = ViewpointInteract.actions, ViewpointInteract.target
    local actions, targets = {}, {}
    local result = { labels = {}, enabled = {}, deliberate = {}, tips = {}, icons = {}, seen = 0 }
    local ok, failure = pcall(function()
        for i = 0, candidates:size() - 1 do
            local info = nativeHarvest(player, candidates:get(i))
            if info.why then error(info.why) end
            result.seen = result.seen + (info.seen or 0)
            for j, action in ipairs(ViewpointInteract.actions) do
                local n = #actions + 1
                actions[n] = action
                targets[n] = ViewpointInteract.target
                -- Names come from VP/the game's translations, including mod-provided names.
                result.labels[n] = info.title and (info.title .. ": " .. info.labels[j]) or info.labels[j]
                result.enabled[n] = info.enabled[j]
                result.deliberate[n] = info.deliberate[j]
                result.tips[n] = info.tips[j]
                result.icons[n] = info.icons[j]
            end
        end
    end)
    if not ok then
        ViewpointInteract.actions, ViewpointInteract.target = savedActions, savedTarget
        return { why = tostring(failure) }
    end
    for i, action in ipairs(actions) do action.oldPointTarget = targets[i] end
    ViewpointInteract.actions = actions
    ViewpointInteract.target = { square = object:getSquare(), object = object }
    return result
end

function ViewpointInteract.run(player, index, side)
    local action = ViewpointInteract.actions[index]
    local previous = ViewpointInteract.target
    if action and action.oldPointTarget then ViewpointInteract.target = action.oldPointTarget end
    local ok, failure = pcall(nativeRun, player, index, side)
    ViewpointInteract.target = previous
    if not ok then error(failure) end
end
