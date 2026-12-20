using System;
using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace Hearth.Api.Data.Migrations.Sqlite
{
    /// <inheritdoc />
    public partial class AddMoney : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.AddColumn<bool>(
                name: "money_reminder_enabled",
                table: "profiles",
                type: "INTEGER",
                nullable: false,
                // The existing profile gets the same defaults as a new one (Entities.cs): on, at 21:30.
                defaultValue: true);

            migrationBuilder.AddColumn<DateOnly>(
                name: "money_reminder_sent_on",
                table: "profiles",
                type: "TEXT",
                nullable: true);

            migrationBuilder.AddColumn<TimeOnly>(
                name: "money_reminder_time",
                table: "profiles",
                type: "TEXT",
                nullable: false,
                defaultValue: new TimeOnly(21, 30, 0));

            migrationBuilder.CreateTable(
                name: "accounts",
                columns: table => new
                {
                    id = table.Column<Guid>(type: "TEXT", nullable: false),
                    name = table.Column<string>(type: "TEXT", nullable: false),
                    kind = table.Column<string>(type: "TEXT", nullable: false),
                    institution = table.Column<string>(type: "TEXT", nullable: true),
                    last4 = table.Column<string>(type: "TEXT", nullable: true),
                    opening_balance_paise = table.Column<long>(type: "INTEGER", nullable: false),
                    opening_date = table.Column<DateOnly>(type: "TEXT", nullable: false),
                    credit_limit_paise = table.Column<long>(type: "INTEGER", nullable: true),
                    statement_day = table.Column<int>(type: "INTEGER", nullable: true),
                    due_day = table.Column<int>(type: "INTEGER", nullable: true),
                    archived = table.Column<bool>(type: "INTEGER", nullable: false),
                    sort_order = table.Column<int>(type: "INTEGER", nullable: false),
                    notes = table.Column<string>(type: "TEXT", nullable: true),
                    created_at = table.Column<DateTimeOffset>(type: "TEXT", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_accounts", x => x.id);
                    table.CheckConstraint("ck_accounts_credit_limit", "credit_limit_paise IS NULL OR credit_limit_paise >= 0");
                    table.CheckConstraint("ck_accounts_due_day", "due_day IS NULL OR due_day BETWEEN 1 AND 31");
                    table.CheckConstraint("ck_accounts_kind", "kind IN ('bank', 'cash', 'wallet', 'card', 'loan')");
                    table.CheckConstraint("ck_accounts_statement_day", "statement_day IS NULL OR statement_day BETWEEN 1 AND 31");
                });

            migrationBuilder.CreateTable(
                name: "categories",
                columns: table => new
                {
                    id = table.Column<Guid>(type: "TEXT", nullable: false),
                    name = table.Column<string>(type: "TEXT", nullable: false),
                    kind = table.Column<string>(type: "TEXT", nullable: false),
                    parent_id = table.Column<Guid>(type: "TEXT", nullable: true),
                    key = table.Column<string>(type: "TEXT", nullable: true),
                    archived = table.Column<bool>(type: "INTEGER", nullable: false),
                    sort_order = table.Column<int>(type: "INTEGER", nullable: false),
                    created_at = table.Column<DateTimeOffset>(type: "TEXT", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_categories", x => x.id);
                    table.CheckConstraint("ck_categories_kind", "kind IN ('expense', 'income')");
                    table.ForeignKey(
                        name: "FK_categories_categories_parent_id",
                        column: x => x.parent_id,
                        principalTable: "categories",
                        principalColumn: "id",
                        onDelete: ReferentialAction.Restrict);
                });

            migrationBuilder.CreateTable(
                name: "holdings",
                columns: table => new
                {
                    id = table.Column<Guid>(type: "TEXT", nullable: false),
                    name = table.Column<string>(type: "TEXT", nullable: false),
                    kind = table.Column<string>(type: "TEXT", nullable: false),
                    institution = table.Column<string>(type: "TEXT", nullable: true),
                    opening_invested_paise = table.Column<long>(type: "INTEGER", nullable: false),
                    maturity_date = table.Column<DateOnly>(type: "TEXT", nullable: true),
                    archived = table.Column<bool>(type: "INTEGER", nullable: false),
                    notes = table.Column<string>(type: "TEXT", nullable: true),
                    created_at = table.Column<DateTimeOffset>(type: "TEXT", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_holdings", x => x.id);
                    table.CheckConstraint("ck_holdings_kind", "kind IN ('mutual_fund', 'stock', 'fd', 'rd', 'ppf', 'epf', 'nps', 'gold', 'bond', 'other')");
                    table.CheckConstraint("ck_holdings_opening_invested", "opening_invested_paise >= 0");
                });

            migrationBuilder.CreateTable(
                name: "push_subscriptions",
                columns: table => new
                {
                    id = table.Column<Guid>(type: "TEXT", nullable: false),
                    endpoint = table.Column<string>(type: "TEXT", nullable: false),
                    p256dh = table.Column<string>(type: "TEXT", nullable: false),
                    auth = table.Column<string>(type: "TEXT", nullable: false),
                    last_ok_at = table.Column<DateTimeOffset>(type: "TEXT", nullable: true),
                    created_at = table.Column<DateTimeOffset>(type: "TEXT", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_push_subscriptions", x => x.id);
                });

            migrationBuilder.CreateTable(
                name: "holding_values",
                columns: table => new
                {
                    id = table.Column<Guid>(type: "TEXT", nullable: false),
                    holding_id = table.Column<Guid>(type: "TEXT", nullable: false),
                    date = table.Column<DateOnly>(type: "TEXT", nullable: false),
                    value_paise = table.Column<long>(type: "INTEGER", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_holding_values", x => x.id);
                    table.CheckConstraint("ck_holding_values_value", "value_paise >= 0");
                    table.ForeignKey(
                        name: "FK_holding_values_holdings_holding_id",
                        column: x => x.holding_id,
                        principalTable: "holdings",
                        principalColumn: "id",
                        onDelete: ReferentialAction.Cascade);
                });

            migrationBuilder.CreateTable(
                name: "recurring",
                columns: table => new
                {
                    id = table.Column<Guid>(type: "TEXT", nullable: false),
                    name = table.Column<string>(type: "TEXT", nullable: false),
                    type = table.Column<string>(type: "TEXT", nullable: false),
                    amount_paise = table.Column<long>(type: "INTEGER", nullable: true),
                    account_id = table.Column<Guid>(type: "TEXT", nullable: false),
                    to_account_id = table.Column<Guid>(type: "TEXT", nullable: true),
                    holding_id = table.Column<Guid>(type: "TEXT", nullable: true),
                    category_id = table.Column<Guid>(type: "TEXT", nullable: true),
                    tags = table.Column<string>(type: "TEXT", nullable: false),
                    first_due = table.Column<DateOnly>(type: "TEXT", nullable: false),
                    every_months = table.Column<int>(type: "INTEGER", nullable: true),
                    ends_on = table.Column<DateOnly>(type: "TEXT", nullable: true),
                    remind_days = table.Column<int>(type: "INTEGER", nullable: false),
                    autopay = table.Column<bool>(type: "INTEGER", nullable: false),
                    active = table.Column<bool>(type: "INTEGER", nullable: false),
                    link = table.Column<string>(type: "TEXT", nullable: true),
                    notes = table.Column<string>(type: "TEXT", nullable: true),
                    created_at = table.Column<DateTimeOffset>(type: "TEXT", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_recurring", x => x.id);
                    table.CheckConstraint("ck_recurring_amount", "amount_paise IS NULL OR amount_paise >= 0");
                    table.CheckConstraint("ck_recurring_every_months", "every_months IS NULL OR every_months IN (1, 2, 3, 6, 12)");
                    table.CheckConstraint("ck_recurring_invest", "type <> 'invest' OR holding_id IS NOT NULL");
                    table.CheckConstraint("ck_recurring_remind_days", "remind_days BETWEEN 0 AND 30");
                    table.CheckConstraint("ck_recurring_transfer", "type <> 'transfer' OR (to_account_id IS NOT NULL AND to_account_id <> account_id)");
                    table.CheckConstraint("ck_recurring_type", "type IN ('expense', 'income', 'transfer', 'invest')");
                    table.ForeignKey(
                        name: "FK_recurring_accounts_account_id",
                        column: x => x.account_id,
                        principalTable: "accounts",
                        principalColumn: "id",
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_recurring_accounts_to_account_id",
                        column: x => x.to_account_id,
                        principalTable: "accounts",
                        principalColumn: "id",
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_recurring_categories_category_id",
                        column: x => x.category_id,
                        principalTable: "categories",
                        principalColumn: "id",
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_recurring_holdings_holding_id",
                        column: x => x.holding_id,
                        principalTable: "holdings",
                        principalColumn: "id",
                        onDelete: ReferentialAction.Restrict);
                });

            migrationBuilder.CreateTable(
                name: "transactions",
                columns: table => new
                {
                    id = table.Column<Guid>(type: "TEXT", nullable: false),
                    date = table.Column<DateOnly>(type: "TEXT", nullable: false),
                    type = table.Column<string>(type: "TEXT", nullable: false),
                    amount_paise = table.Column<long>(type: "INTEGER", nullable: false),
                    account_id = table.Column<Guid>(type: "TEXT", nullable: false),
                    to_account_id = table.Column<Guid>(type: "TEXT", nullable: true),
                    holding_id = table.Column<Guid>(type: "TEXT", nullable: true),
                    category_id = table.Column<Guid>(type: "TEXT", nullable: true),
                    tags = table.Column<string>(type: "TEXT", nullable: false),
                    payee = table.Column<string>(type: "TEXT", nullable: true),
                    note = table.Column<string>(type: "TEXT", nullable: true),
                    recurring_id = table.Column<Guid>(type: "TEXT", nullable: true),
                    due_date = table.Column<DateOnly>(type: "TEXT", nullable: true),
                    status = table.Column<string>(type: "TEXT", nullable: false),
                    created_at = table.Column<DateTimeOffset>(type: "TEXT", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_transactions", x => x.id);
                    table.CheckConstraint("ck_transactions_amount", "type = 'adjustment' OR amount_paise >= 0");
                    table.CheckConstraint("ck_transactions_holding", "type NOT IN ('invest', 'redeem') OR holding_id IS NOT NULL");
                    table.CheckConstraint("ck_transactions_status", "status IN ('confirmed', 'unconfirmed', 'skipped')");
                    table.CheckConstraint("ck_transactions_transfer", "type <> 'transfer' OR (to_account_id IS NOT NULL AND to_account_id <> account_id)");
                    table.CheckConstraint("ck_transactions_type", "type IN ('expense', 'income', 'transfer', 'invest', 'redeem', 'adjustment')");
                    table.ForeignKey(
                        name: "FK_transactions_accounts_account_id",
                        column: x => x.account_id,
                        principalTable: "accounts",
                        principalColumn: "id",
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_transactions_accounts_to_account_id",
                        column: x => x.to_account_id,
                        principalTable: "accounts",
                        principalColumn: "id",
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_transactions_categories_category_id",
                        column: x => x.category_id,
                        principalTable: "categories",
                        principalColumn: "id",
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_transactions_holdings_holding_id",
                        column: x => x.holding_id,
                        principalTable: "holdings",
                        principalColumn: "id",
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_transactions_recurring_recurring_id",
                        column: x => x.recurring_id,
                        principalTable: "recurring",
                        principalColumn: "id",
                        onDelete: ReferentialAction.SetNull);
                });

            migrationBuilder.CreateIndex(
                name: "IX_categories_key",
                table: "categories",
                column: "key",
                unique: true);

            migrationBuilder.CreateIndex(
                name: "IX_categories_parent_id",
                table: "categories",
                column: "parent_id");

            migrationBuilder.CreateIndex(
                name: "IX_holding_values_holding_id_date",
                table: "holding_values",
                columns: new[] { "holding_id", "date" },
                unique: true);

            migrationBuilder.CreateIndex(
                name: "IX_push_subscriptions_endpoint",
                table: "push_subscriptions",
                column: "endpoint",
                unique: true);

            migrationBuilder.CreateIndex(
                name: "IX_recurring_account_id",
                table: "recurring",
                column: "account_id");

            migrationBuilder.CreateIndex(
                name: "IX_recurring_category_id",
                table: "recurring",
                column: "category_id");

            migrationBuilder.CreateIndex(
                name: "IX_recurring_holding_id",
                table: "recurring",
                column: "holding_id");

            migrationBuilder.CreateIndex(
                name: "IX_recurring_to_account_id",
                table: "recurring",
                column: "to_account_id");

            migrationBuilder.CreateIndex(
                name: "IX_transactions_account_id",
                table: "transactions",
                column: "account_id");

            migrationBuilder.CreateIndex(
                name: "IX_transactions_category_id",
                table: "transactions",
                column: "category_id");

            migrationBuilder.CreateIndex(
                name: "IX_transactions_date",
                table: "transactions",
                column: "date");

            migrationBuilder.CreateIndex(
                name: "IX_transactions_holding_id",
                table: "transactions",
                column: "holding_id");

            migrationBuilder.CreateIndex(
                name: "IX_transactions_recurring_id_due_date",
                table: "transactions",
                columns: new[] { "recurring_id", "due_date" },
                unique: true);

            migrationBuilder.CreateIndex(
                name: "IX_transactions_to_account_id",
                table: "transactions",
                column: "to_account_id");
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropTable(
                name: "holding_values");

            migrationBuilder.DropTable(
                name: "push_subscriptions");

            migrationBuilder.DropTable(
                name: "transactions");

            migrationBuilder.DropTable(
                name: "recurring");

            migrationBuilder.DropTable(
                name: "accounts");

            migrationBuilder.DropTable(
                name: "categories");

            migrationBuilder.DropTable(
                name: "holdings");

            migrationBuilder.DropColumn(
                name: "money_reminder_enabled",
                table: "profiles");

            migrationBuilder.DropColumn(
                name: "money_reminder_sent_on",
                table: "profiles");

            migrationBuilder.DropColumn(
                name: "money_reminder_time",
                table: "profiles");
        }
    }
}
