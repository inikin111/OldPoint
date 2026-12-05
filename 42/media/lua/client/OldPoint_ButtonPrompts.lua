require "ISUI/ISButtonPrompt"

local buttons = {
    { "X", "xPrompt", "buttonX" },
    { "Y", "yPrompt", "buttonY" },
    { "A", "aPrompt", "buttonA" },
    { "B", "bPrompt", "buttonB" },
    { "LB", "lbPrompt", "buttonLB" },
    { "RB", "rbPrompt", "buttonRB" },
}

local moveIcons = {
    pickup = "movableIconPickup", place = "movableIconPlace", rotate = "movableIconRotate",
    scrap = "movableIconScrap", repair = "moveableIconRepair",
}

local vanillaTop = ISButtonPrompt.getTopOf
local vanillaPrerender = ISButtonPrompt.prerender

local function overheadActive()
    return OldPointBridge and OldPointBridge.topDownActive()
end

function ISButtonPrompt:getTopOf()
    -- The vanilla minimap uses this boundary to stay above the prompts.
    if self.oldPointPromptTop and overheadActive() then return self.oldPointPromptTop end
    return vanillaTop(self)
end

function ISButtonPrompt:prerender()
    self.oldPointPromptTop = nil
    if not overheadActive() then return vanillaPrerender(self) end
    if self.player == 0 and OldPointBridge.controllerCameraPanelActive and OldPointBridge.controllerCameraPanelActive() then return end
    local player = self.player
    if player == 0 and OldPointBridge.controllerItemMenuShown and OldPointBridge.controllerItemMenuShown() then
        return
    end
    local pad = player and JoypadState.players[player + 1]
    if not pad or not pad.player or not isJoypadConnected(pad.id) then return end

    local focus = getFocusForPlayer(player)
    if focus then
        if not focus.overrideBPrompt then return end
        if focus.isValidPrompt and focus:isValidPrompt() then
            for _, button in ipairs(buttons) do
                local getter = focus["get" .. button[1] .. "Prompt"]
                self["set" .. button[1] .. "Prompt"](self, getter and getter(focus) or nil, nil)
            end
        end
    end

    local drag = player > 0 and getCell():getDrag(player)
    local moveIcon
    if drag and drag.isMoveableCursor then
        local key = moveIcons[drag:getMoveableMode()]
        if key then moveIcon = self[key] end
    end

    local text = getTextManager()
    local font = UIFont.NewLarge
    local fontHeight = text:getFontFromEnum(font):getLineHeight()
    local count = moveIcon and 1 or 0
    local iconWidth = moveIcon and moveIcon:getWidthOrig() or 32
    local contentHeight = math.max(fontHeight, moveIcon and moveIcon:getHeightOrig() or 32)
    local labelWidth = 0
    for _, button in ipairs(buttons) do
        local label = self[button[2]]
        if label then
            local icon = self[button[3]]
            count = count + 1
            iconWidth = math.max(iconWidth, icon:getWidth())
            contentHeight = math.max(contentHeight, icon:getHeight())
            labelWidth = math.max(labelWidth, text:MeasureStringX(font, label))
        end
    end
    if count == 0 then return end

    local left, top = getPlayerScreenLeft(player), getPlayerScreenTop(player)
    local width, height = getPlayerScreenWidth(player), getPlayerScreenHeight(player)
    local right = left + width - 32
    local clock = UIManager.getClock()
    if getNumActivePlayers() > 1 and clock and clock:isVisible() and
            top + height > clock:getY() and left < clock:getX() then
        right = right - clock:getWidth() / 2
    end
    local gap = 11
    local columnWidth = iconWidth + gap + labelWidth
    local x = math.floor(math.max(left + 16, right - columnWidth))
    local textX = x + iconWidth + gap
    local textScale = math.min(1, math.max(1, right - textX) / math.max(1, labelWidth))
    local rowHeight = contentHeight + math.ceil(contentHeight / 2)
    local bottom = top + height - math.max(40, fontHeight + 12)
    local y = math.floor(math.min(top + height * 0.74, bottom - contentHeight - (count - 1) * rowHeight))
    self.oldPointPromptTop = y

    for _, button in ipairs(buttons) do
        local label = self[button[2]]
        if label then
            local icon = self[button[3]]
            local pressed = (button[1] == "X" or button[1] == "A") and JoypadButton[button[1]]:isDown(pad.id)
            local offset = pressed and 3 or 0
            self:drawTexture(icon, x + offset, y + (contentHeight - icon:getHeight()) / 2 + offset, 0.9, 1, 1, 1)
            self:drawTextZoomed(label, textX, y + (contentHeight - fontHeight * textScale) / 2,
                    textScale, 1, 1, 1, 0.9, font)
            y = y + rowHeight
        end
    end
    if moveIcon then
        self:drawTexture(moveIcon, x, y + (contentHeight - moveIcon:getHeightOrig()) / 2, 0.9, 1, 1, 1)
    end
end
