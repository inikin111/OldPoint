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

-- Both the prompt panel and command-based hints reference these same texture getters.
local function stylePadKey(getter, label)
    local original = getter.getTexture
    local texture
    function getter:getTexture()
        if overheadActive() and JoypadState.players[1] and JoypadState.players[1].isActive then
            texture = texture or getTexture("media/ui/OldPointPad/" .. label .. ".png")
            if texture then return texture end
        end
        return original(self)
    end
    function getter:getWidthOrig() return self:getTexture():getWidthOrig() end
    function getter:getHeightOrig() return self:getTexture():getHeightOrig() end
end

require "ISUI/Gamepad/JoyPadSetup"
stylePadKey(Joypad.Texture.LBumper, "L")
stylePadKey(Joypad.Texture.RBumper, "R")
stylePadKey(Joypad.Texture.LTrigger, "ZL")
stylePadKey(Joypad.Texture.RTrigger, "ZR")

-- Vanilla clears its reload press timestamp as soon as the character starts aiming.
-- RB also controls overhead distance aim, so track this shared gesture until release.
local nativeRBPress = ISButtonPrompt.onRBPress
local nativeRelease = ISButtonPrompt.onJoypadButtonReleased

local function reloadPlayer(prompt)
    if prompt.player ~= 0 or not overheadActive() or JoypadState.disableReload
            or CharacterJoypadButtonBinding.ReloadWeapon:getJoypadButton() ~= JoypadButton.RightBump
            or isGamePaused() or getFocusForPlayer(0) or getCell():getDrag(0)
            or OldPointBridge.controllerCameraPanelActive() then return end
    local pad = JoypadState.players[1]
    local p = getSpecificPlayer(0)
    if not pad or not pad.isActive or not p or p:isDead() or p:getVehicle()
            or not p:isJoypadButtonsActive() or not ISFirearmRadialMenu.checkWeapon(p) then return end
    local queue = ISTimedActionQueue.queues[p]
    if queue and #queue.queue > 0 then return end
    return p
end

function ISButtonPrompt:onRBPress()
    self.oldPointReloadStart, self.oldPointReloadWeapon = nil, nil
    local p = reloadPlayer(self)
    if not p then return nativeRBPress(self) end
    self.oldPointReloadStart = getTimestampMs()
    self.oldPointReloadWeapon = p:getPrimaryHandItem()
end

function ISButtonPrompt:onJoypadButtonReleased(button, pad)
    if button ~= Joypad.RBumper or not self.oldPointReloadStart then
        return nativeRelease(self, button, pad)
    end
    local elapsed = getTimestampMs() - self.oldPointReloadStart
    local weapon = self.oldPointReloadWeapon
    self.oldPointReloadStart, self.oldPointReloadWeapon = nil, nil
    if elapsed < 0 or elapsed >= 500 then return end
    local p = reloadPlayer(self)
    if p and pad == JoypadState.players[1] and p:getPrimaryHandItem() == weapon then
        ISReloadWeaponAction.BeginAutomaticReload(p, weapon)
    end
end

function ISButtonPrompt:getTopOf()
    -- The vanilla minimap uses this boundary to stay above the prompts.
    if self.oldPointPromptTop and overheadActive() then return self.oldPointPromptTop end
    return vanillaTop(self)
end

function ISButtonPrompt:prerender()
    self.oldPointPromptTop = nil
    if not overheadActive() then return vanillaPrerender(self) end
    local shoulder = self.player == 0 and OldPointPadCameraLB and OldPointBridge.controllerCameraPanelActive()
    if self.player == 0 and not shoulder and OldPointBridge.controllerCameraPanelActive() then return end
    local player = self.player
    if not shoulder and player == 0 and OldPointBridge.controllerItemMenuShown and OldPointBridge.controllerItemMenuShown() then
        return
    end
    local pad = player and JoypadState.players[player + 1]
    if not pad or not pad.player or not isJoypadConnected(pad.id) then return end

    local focus = getFocusForPlayer(player)
    if focus and not shoulder then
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

    local rows = {}
    if shoulder then
        rows[#rows + 1] = {self.buttonX, getText("UI_OldPoint_GroundAttack")}
        if ISFirearmRadialMenu.checkWeapon(getSpecificPlayer(0)) then
            rows[#rows + 1] = {self.buttonY, getText("UI_OldPoint_RackWeapon")}
        end
        if self.aPrompt then rows[#rows + 1] = {self.buttonA, self.aPrompt, "A"} end
        rows[#rows + 1] = {Joypad.Texture.RStickUD, getText("UI_OldPoint_PadZoomHint")}
        rows[#rows + 1] = {Joypad.Texture.RStickLR, getText("UI_OldPoint_PadRotateHint")}
    else
        for _, button in ipairs(buttons) do
            local label = self[button[2]]
            if label then rows[#rows + 1] = {self[button[3]], label, button[1]} end
        end
    end
    local text = getTextManager()
    local font = UIFont.NewLarge
    local fontHeight = text:getFontFromEnum(font):getLineHeight()
    local count = moveIcon and 1 or 0
    local iconWidth = moveIcon and moveIcon:getWidthOrig() or 32
    local contentHeight = math.max(fontHeight, moveIcon and moveIcon:getHeightOrig() or 32)
    local labelWidth = 0
    for _, row in ipairs(rows) do
        local label = row[2]
        if label then
            local icon = row[1]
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

    for _, row in ipairs(rows) do
        local label = row[2]
        if label then
            local icon = row[1]
            local pressed = (row[3] == "X" or row[3] == "A") and JoypadButton[row[3]]:isDown(pad.id)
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
