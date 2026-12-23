# Portable formats (v1)

Project JSON backup contains a schema integer (1), project ID/name/display
unit/currency/revision and independent material groups, including parts, stock,
kerf/trim and remainder threshold. Dimensions are integer nanometres, prices
integer minor units. Restore validates the full snapshot and inserts a separate
project with a fresh ID. Cached plans and invalid local text drafts are not
included. The system picker is the only export/restore interface.

CSV input: UTF-8, optional BOM, RFC 4180 quoting, header `label,length,quantity`.
Input unit is explicit (the current project unit). Comma is the default
column separator; tab and semicolon are selectable. Dot is the default
decimal separator; comma is selectable. The alternate punctuation is rejected
in lengths; grouping separators are not supported. Duplicates are retained.

CSV results: one row per ordered piece, exact integer nanometre columns. The
schema, project ID, revision, mode, objective, status, group and stock instance
identify a verified snapshot. Per-bar loss and remainder columns are repeated
for convenience; aggregate them **once per (group_id, stock_id, stock_ordinal)**,
not once per piece. Text cells are quoted and embedded quotes doubled. A
leading apostrophe protects potentially executable spreadsheet text; numeric
columns remain numeric. This CSV is not a machine control file.

PDF uses the active app language (English or Ukrainian) and shows exact millimetres, ordered cuts, bar losses and remainder, purchase
summary, status, physical convention and verification reminder. A4 and Letter
are supported. Only complete independently validated plans can be exported.
