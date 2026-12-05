JoypadButton = { RightBump = 5 }
for _, key in ipairs({"LBumper", "RBumper", "LTrigger", "RTrigger"}) do
    Joypad.Texture[key] = {
        getTexture = function() return "vanilla" end,
        getFileNamePrefix = function() return "XBOX" end,
    }
end
Joypad.RBumper = JoypadButton.RightBump
CharacterJoypadButtonBinding = { ReloadWeapon = { getJoypadButton = function() return 5 end } }
function getCell() return { getDrag = function() end } end
local gun = {}
function player:getPrimaryHandItem() return gun end
function player:isJoypadButtonsActive() return true end
ISFirearmRadialMenu = { checkWeapon = function() return true end }
ISTimedActionQueue = { queues = {} }
reloads, nativePresses, nativeReleases = 0, 0, 0
ISReloadWeaponAction = { BeginAutomaticReload = function(p, w)
    assert(p == player and w == gun)
    reloads = reloads + 1
end }
function ISButtonPrompt:onRBPress() nativePresses = nativePresses + 1 end
function ISButtonPrompt:onJoypadButtonReleased() nativeReleases = nativeReleases + 1 end
