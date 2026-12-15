# weighted-button-layout Specification

## Purpose

Allows controller layouts to assign different relative widths to buttons and noninteractive labels in a row, while keeping existing layouts equal-width by default and ensuring item text remains visible.

## Requirements

### Requirement: Weighted row items
Each button or label item MAY specify a positive numeric width weight. When the weight is omitted, the system MUST use a weight of 100.

#### Scenario: Omitted weights preserve equal sizing
- **WHEN** a row contains buttons or labels without configured weights
- **THEN** each item is assigned the default weight of 100

#### Scenario: Configured item weight is used
- **WHEN** a button or label supplies a positive numeric weight
- **THEN** the system uses that value as the item's width weight

### Requirement: Proportional row widths
The client MUST allocate the available width of each row among its buttons and labels in proportion to their width weights.

#### Scenario: Unequal weights share the row proportionally
- **WHEN** a row contains items with weights 50 and 200
- **THEN** the first item receives one fifth and the second receives four fifths of the available row width

#### Scenario: Equal weights retain equal widths
- **WHEN** every item in a row has the same width weight
- **THEN** the items receive equal shares of the available row width

### Requirement: Noninteractive labels
A row MAY contain label items that display text or act as empty spacers. Labels MUST NOT dispatch input actions, and their configured order relative to buttons MUST be preserved.

#### Scenario: Labeled item appears between buttons
- **WHEN** a row contains a label between two buttons
- **THEN** the client displays the label in that position and does not dispatch an input action for it

#### Scenario: Empty label reserves weighted space
- **WHEN** a row contains a label with no text
- **THEN** the client displays no text for that item while reserving its proportional share of row width

#### Scenario: Row contains only a label
- **WHEN** a row contains a label and no buttons
- **THEN** the client displays the label as a noninteractive row item

### Requirement: Item text fits available space
The client MUST automatically reduce the font size of nonempty button and label text as needed to make the full text visible within the item's allocated area. There is no minimum font size.

#### Scenario: Text shrinks to fit a narrow item
- **WHEN** a button or label's text does not fit its allocated area at the current font size
- **THEN** the client reduces its font size until the full text is visible without clipping or truncation