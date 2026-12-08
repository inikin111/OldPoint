require "ISUI/ISPanelJoypad"
require "ISUI/ISJoystickButtonRadialMenu"
require "ISUI/ISButtonPrompt"

-- Keep the native left-stick hold/release state and action callbacks. Only its
-- presentation and right-stick ownership change in OldPoint controller mode.
local nativeDown = ISJoystickButtonRadialMenu.onJoypadDown
local nativeRelease = ISJoystickButtonRadialMenu.onJoypadButtonReleased
local nativeDisplay = ISJoystickButtonRadialMenu.displayLeft
local nativeRepeat = ISJoystickButtonRadialMenu.onRepeatLeftStickButton
local nativePromptUpdate = ISButtonPrompt.update
local Panel = ISPanelJoypad:derive("OldPointControllerCameraPanel")
local panel
local lbWasDown = false
local pendingLB
local holdMillis = 300

local function inventoryOpen()
    local inventory, loot = getPlayerInventory(0), getPlayerLoot(0)
    return (inventory and inventory:isVisible()) or (loot and loot:isVisible())
end

local function groundAttack(player)
    player:setAimAtFloor(true)
    player:AttemptAttack()
end

local savedAutoWalk = false

local function eligible(pad)
    local player = pad and pad.player == 0 and getSpecificPlayer(0)
    return player and not player:isDead() and not player:getVehicle()
        and pad.isActive and isJoypadConnected(pad.id)
        and OldPointBridge and OldPointBridge.topDownActive()
end

local function close(nativeReleased)
    local old = panel
    if not old then return end
    panel = nil
    OldPointBridge.setControllerCameraPanel(false)
    old:removeFromUIManager()
    if getFocusForPlayer(0) == old then
        setJoypadFocus(0, nil)
        setPlayerButtonsActive(0, true)
    end
    local player = getSpecificPlayer(0)
    if not old.shoulder and not nativeReleased and player and not player:getVehicle() then
        nativeRelease(Joypad.LStickButton, old.pad)
    end
    if player and not old.shoulder then player:setJoypadIgnoreAimUntilCentered(true) end
end

function Panel:onJoypadDown(button, pad)
    if not eligible(pad) then return end
    if self.shoulder then
        local player = getSpecificPlayer(0)
        if not JoypadButton.LeftBump:isDown(pad.id) then return end
        if button == Joypad.XButton then
            groundAttack(player)
        elseif button == Joypad.YButton and ISFirearmRadialMenu.checkWeapon(player) then
            ISReloadWeaponAction.OnPressRackButton(player, player:getPrimaryHandItem(), false)
        end
        return
    end
    if not isJoypadLeftStickButtonPressed(pad.id) then return end
    local player = getSpecificPlayer(0)
    if button == Joypad.XButton then
        ISJoystickButtonRadialMenu.onToggleCrouch(player)
    elseif button == Joypad.YButton then
        ISJoystickButtonRadialMenu.onToggleAutoWalk(player)
        savedAutoWalk = player:isAutoWalk()
        -- Native release resumes the new auto-walk state, once the hold ends.
        player:setAutoWalk(false)
    elseif button == Joypad.BButton then
        ISJoystickButtonRadialMenu.onToggleSit(player)
        savedAutoWalk = false
    end
end

function Panel:onJoypadButtonReleased(button, pad)
    -- The normal controller dispatcher has already called nativeRelease.
    if button == (self.shoulder and Joypad.LBumper or Joypad.LStickButton) then close(true) end
end

local function arrow(ui, x, y, dx, dy)
    local tipX, tipY = x + dx * 15, y + dy * 15
    ui:drawLine(nil, x, y, tipX, tipY, 2, 1, 1, 1, 1)
    ui:drawLine(nil, tipX, tipY, tipX - dx * 7 + dy * 5, tipY - dy * 7 - dx * 5, 2, 1, 1, 1, 1)
    ui:drawLine(nil, tipX, tipY, tipX - dx * 7 - dy * 5, tipY - dy * 7 + dx * 5, 2, 1, 1, 1, 1)
end

function Panel:prerender()
    local player = getSpecificPlayer(0)
    if not player then return end
    if self.shoulder then return end
    self:drawRect(0, 0, self.width, self.height, 0.86, 0.055, 0.06, 0.06)
    local cards = {
        { "crouch", player:isSneaking(), Joypad.Texture.XButton, "UI_OldPoint_PadCrouch" },
        { "autowalk", savedAutoWalk, Joypad.Texture.YButton, "UI_OldPoint_PadAutoWalk" },
        { "sit", player:isSitOnGround(), Joypad.Texture.BButton, "UI_OldPoint_PadSit" },
    }
    local cardWidth = (self.width - 32) / 3
    for i, card in ipairs(cards) do
        local x = 16 + (i - 1) * cardWidth
        self:drawRect(x, 14, cardWidth - 2, 140, 0.9, 0.19, 0.20, 0.20)
        local icon = getTexture("media/ui/emotes/" .. card[1] .. (card[2] and "_off.png" or "_on.png"))
        self:drawTextureScaledAspect(icon, x + (cardWidth - 64) / 2, 32, 64, 64, 1, 1, 1, 1)
        local label = getText(card[4])
        local labelWidth = getTextManager():MeasureStringX(UIFont.Medium, label)
        local buttonX = x + (cardWidth - labelWidth - 38) / 2
        self:drawTextureScaledAspect(card[3], buttonX, 112, 28, 28, 1, 1, 1, 1)
        self:drawText(label, buttonX + 38, 116, 1, 1, 1, 1, UIFont.Medium)
    end
    if not self.camera then return end
    local zoomLabel, rotateLabel = getText("UI_OldPoint_PadCameraZoom"), getText("UI_OldPoint_PadCameraRotate")
    local zoomWidth = getTextManager():MeasureStringX(UIFont.Medium, zoomLabel)
    local rotateWidth = getTextManager():MeasureStringX(UIFont.Medium, rotateLabel)
    local x = (self.width - (zoomWidth + rotateWidth + 224)) / 2 + 42
    local y = 210
    self:drawTextureScaledAspect(Joypad.Texture.RStick, x - 17, y - 17, 34, 34, 1, 1, 1, 1)
    arrow(self, x, y - 24, 0, -1)
    arrow(self, x, y + 24, 0, 1)
    self:drawText(zoomLabel, x + 48, y - 10, 1, 1, 1, 1, UIFont.Medium)
    x = x + 48 + zoomWidth + 74
    self:drawTextureScaledAspect(Joypad.Texture.RStick, x - 17, y - 17, 34, 34, 1, 1, 1, 1)
    arrow(self, x - 24, y, -1, 0)
    arrow(self, x + 24, y, 1, 0)
    self:drawText(rotateLabel, x + 48, y - 10, 1, 1, 1, 1, UIFont.Medium)
end

function ISJoystickButtonRadialMenu.onJoypadDown(button, pad)
    if button == Joypad.LStickButton and eligible(pad) then
        savedAutoWalk = getSpecificPlayer(0):isAutoWalk()
    end
    return nativeDown(button, pad)
end

function ISJoystickButtonRadialMenu.onJoypadButtonReleased(button, pad)
    nativeRelease(button, pad)
    if panel and not panel.shoulder and pad.player == 0 and button == Joypad.LStickButton then close(true) end
end

local function display(pad, shoulder)
    if panel or isGamePaused() or getFocusForPlayer(0) then return end
    local width = 470
    for _, key in ipairs({ "UI_OldPoint_PadCrouch", "UI_OldPoint_PadAutoWalk", "UI_OldPoint_PadSit" }) do
        width = math.max(width, 32 + 3 * (getTextManager():MeasureStringX(UIFont.Medium, getText(key)) + 64))
    end
    width = math.max(width, 256 + getTextManager():MeasureStringX(UIFont.Medium, getText("UI_OldPoint_PadCameraZoom"))
        + getTextManager():MeasureStringX(UIFont.Medium, getText("UI_OldPoint_PadCameraRotate")))
    local camera = shoulder or OldPointPadCameraLB == false
    local height = camera and 266 or 168
    local screenWidth, screenHeight = getPlayerScreenWidth(0), getPlayerScreenHeight(0)
    panel = Panel:new(getPlayerScreenLeft(0) + (screenWidth - width) / 2,
        getPlayerScreenTop(0) + math.max(0, math.min(screenHeight * 0.72, screenHeight - height - 40)), width, height)
    panel.shoulder = shoulder
    panel.camera = camera
    if shoulder then
        -- Only own controller focus. ISButtonPrompt draws the shoulder controls.
        panel:setWidth(1)
        panel:setHeight(1)
    end
    panel.pad = pad
    panel.ignoreAim = true
    panel.disableJoypadNavigation = true
    panel:initialise()
    panel:addToUIManager()
    OldPointBridge.setControllerCameraPanel(camera)
    if not shoulder then
        setJoypadFocus(0, panel)
        setPlayerButtonsActive(0, false)
        getSpecificPlayer(0):setJoypadIgnoreAimUntilCentered(true)
    end
end

function ISJoystickButtonRadialMenu.displayLeft(pad)
    if not eligible(pad) then return nativeDisplay(pad) end
    display(pad, false)
end

-- Capture only the two modified actions. A continues through the native
-- world interaction dispatcher, even while the HUD prompts are hidden.
for method, button in pairs({onXPress = Joypad.XButton, onYPress = Joypad.YButton}) do
    local original, chord = ISButtonPrompt[method], button
    ISButtonPrompt[method] = function(self)
        if self.player == 0 and panel and panel.shoulder and JoypadButton.LeftBump:isDown(panel.pad.id) then
            panel:onJoypadDown(chord, panel.pad)
            return
        end
        return original(self)
    end
end

local nativeLB = ISButtonPrompt.onLBPress
function ISButtonPrompt:onLBPress()
    local pad = JoypadState.players[1]
    if self.player == 0 and OldPointPadCameraLB ~= false and eligible(pad)
            and not getFocusForPlayer(0) and not inventoryOpen() and not isGamePaused() then
        pendingLB = pendingLB or {pad = pad, start = getTimestampMs(), aiming = getSpecificPlayer(0):isAiming()}
        return
    end
    return nativeLB(self)
end

local nativePromptRelease = ISButtonPrompt.onJoypadButtonReleased
function ISButtonPrompt:onJoypadButtonReleased(button, pad)
    if button == Joypad.LBumper and pendingLB and pendingLB.pad == pad then
        local press = pendingLB
        pendingLB = nil
        if eligible(pad) and OldPointPadCameraLB and not inventoryOpen() and not getFocusForPlayer(0)
                and not isGamePaused() and press.aiming and getSpecificPlayer(0):isAiming()
                and getTimestampMs() - press.start < holdMillis then
            groundAttack(getSpecificPlayer(0))
        end
    end
    return nativePromptRelease(self, button, pad)
end

function ISJoystickButtonRadialMenu.onRepeatLeftStickButton(pad)
    if panel and pad.player == 0 then return end
    return nativeRepeat(pad)
end

function ISButtonPrompt:update()
    -- Prevent another held-button radial from taking over this panel.
    if panel and not panel.shoulder and self.player == 0 then return end
    return nativePromptUpdate(self)
end

Events.OnTickEvenPaused.Add(function()
    local current = JoypadState.players[1]
    local down = eligible(current) and JoypadButton.LeftBump:isDown(current.id)
    if down and not lbWasDown and not panel and not pendingLB and OldPointPadCameraLB
            and not inventoryOpen() and not getFocusForPlayer(0) and not isGamePaused() then
        pendingLB = {pad = current, start = getTimestampMs(), aiming = getSpecificPlayer(0):isAiming()}
    end
    lbWasDown = down
    if pendingLB then
        local pad = pendingLB.pad
        if not eligible(pad) or not OldPointPadCameraLB or inventoryOpen() or isGamePaused() or getFocusForPlayer(0) then
            pendingLB = nil
        elseif not JoypadButton.LeftBump:isDown(pad.id) then
            if pendingLB.aiming and getSpecificPlayer(0):isAiming() and getTimestampMs() - pendingLB.start < holdMillis then groundAttack(getSpecificPlayer(0)) end
            pendingLB = nil
        elseif getTimestampMs() - pendingLB.start >= holdMillis then
            pendingLB = nil
            display(pad, true)
        end
    end
    if not panel then return end
    local pad = panel.pad
    if not eligible(pad) or (panel.camera and not OldPointBridge.controllerCameraPanelActive())
            or JoypadState.players[1] ~= pad or isGamePaused()
            or (panel.shoulder and (inventoryOpen() or not OldPointPadCameraLB or not JoypadButton.LeftBump:isDown(pad.id)))
            or (not panel.shoulder and not isJoypadLeftStickButtonPressed(pad.id)) or (getFocusForPlayer(0) ~= (not panel.shoulder and panel or nil)) then
        close(false)
        return
    end
    if not panel.camera then return end
    OldPointBridge.updateControllerCameraPanel(getJoypadAimingAxisX(pad.id), getJoypadAimingAxisY(pad.id))
end)

Events.OnGameStart.Add(function() pendingLB = nil; close(false) end)
