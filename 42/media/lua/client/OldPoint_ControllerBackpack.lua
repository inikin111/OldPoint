function OldPointBackpackInput(action, worldItem, worldContainer)
    local player = getSpecificPlayer(0)
    if not player or not OldPointBridge.backpackMenuShown() then return end
    local bag = OldPointBridge.updateCarriedBags(player, action == "cycle")
    if action == "cycle" or not worldContainer then return end
    local from, to = bag, worldContainer
    if action == "take" then from, to = worldContainer, bag end
    if from == to then return end

    local batch = {}
    local function include(item)
        if not item or item:getContainer() ~= from then return end
        if from == bag and (item:isEquipped() or item:isFavorite() or item:isHidden()) then return end
        if not to:isInside(item) and to:isItemAllowed(item) and to:hasRoomFor(player, item) then
            batch[#batch + 1] = item
        end
    end
    if action == "putAll" then
        local items = bag:getItems()
        for i = 0, items:size() - 1 do include(items:get(i)) end
    elseif action == "put" then
        include(OldPointBridge.selectedBackpackItem())
    elseif action == "take" then
        include(worldItem)
    end
    local inventory = getPlayerInventory(0)
    if #batch > 0 and inventory and luautils.walkToContainer(worldContainer, 0) then
        inventory.inventoryPane:transferItemsByWeight(batch, to)
    end
end

local panelActive = false
Events.OnTick.Add(function()
    if OldPointBridge and OldPointBridge.backpackMenuShown and OldPointBridge.backpackMenuShown() then
        OldPointBridge.updateCarriedBags(getSpecificPlayer(0), false)
        panelActive = true
    elseif panelActive then
        panelActive = false
        OldPointBridge.bindBackpack(nil)
    end
end)
