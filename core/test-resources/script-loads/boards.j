globals
    unit array who
    hashtable data = null
    rect everywhere = null
    integer ticks = 0
    integer total = 0
    integer array count
    real array angle
    texttag array tag
    multiboard array board
    group found = null
    group near = null
    string text = ""
    unit seeker = null
endglobals
function Mod takes integer a, integer b returns integer
    return a - (a / b) * b
endfunction
function Report takes nothing returns nothing
    set ticks = ticks + 1
    set total = Mod(total, 1000000)
    call Tell(total)
endfunction
function Board takes multiboard b, integer number returns nothing
    local integer row = 0
    local integer column
    local multiboarditem cell
    loop
        exitwhen row == 12
        set column = 0
        loop
            exitwhen column == 10
            set cell = MultiboardGetItem(b, row, column)
            call MultiboardSetItemValue(cell, "|cffffcc00" + I2S(Mod((ticks / 33 + number) * (row + 1) * column, 997)) + "|r")
            call MultiboardSetItemValueColor(cell, 255, 200 - column, 100 + row, 255)
            call MultiboardSetItemWidth(cell, 0.03 + 0.01 * column)
            call MultiboardSetItemStyle(cell, true, column == 0)
            call MultiboardReleaseItem(cell)
            set column = column + 1
        endloop
        set row = row + 1
    endloop
    call MultiboardSetTitleText(b, "Time " + I2S(ticks))
    set cell = null
endfunction
function Tick takes nothing returns nothing
    if Mod(ticks, 33) < 10 then
        call Board(board[Mod(ticks, 33)], Mod(ticks, 33))
    endif
    call Report()
endfunction
function StartBoards takes nothing returns nothing
    local integer i = 0
    loop
        exitwhen i == 10
        set board[i] = CreateMultiboard()
        call MultiboardSetColumnCount(board[i], 10)
        call MultiboardSetRowCount(board[i], 12)
        call MultiboardDisplay(board[i], i == 0)
        set i = i + 1
    endloop
endfunction
function main takes nothing returns nothing
    local integer i = 0
    set everywhere = Rect(0.0, 0.0, 4000.0, 4000.0)
    set data = InitHashtable()
    loop
        exitwhen i == 120
        set who[i] = Mage(Mod(i, 2), i)
        call SetUnitUserData(who[i], i)
        set i = i + 1
    endloop
    call StartBoards()
    call TimerStart(CreateTimer(), 0.03, true, function Tick)
endfunction
