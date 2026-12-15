using dotnet_service.Data;
using Microsoft.EntityFrameworkCore.Infrastructure;
using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace dotnet_service.Migrations;

[DbContext(typeof(SmartServiceDbContext))]
[Migration("20261213000200_AssignmentLifecycleVersion")]
public partial class AssignmentLifecycleVersion : Migration
{
    protected override void Up(MigrationBuilder migrationBuilder)
    {
        migrationBuilder.AddColumn<long>(
            name: "LastAppliedLifecycleVersion",
            table: "Assignments",
            type: "bigint",
            nullable: false,
            defaultValue: 0L);

        migrationBuilder.AddColumn<string>(
            name: "LastAppliedIdempotencyKey",
            table: "Assignments",
            type: "character varying(100)",
            maxLength: 100,
            nullable: true);

        migrationBuilder.AddColumn<string>(
            name: "LastAppliedCommand",
            table: "Assignments",
            type: "character varying(32)",
            maxLength: 32,
            nullable: true);
    }

    protected override void Down(MigrationBuilder migrationBuilder)
    {
        migrationBuilder.DropColumn(name: "LastAppliedCommand", table: "Assignments");
        migrationBuilder.DropColumn(name: "LastAppliedIdempotencyKey", table: "Assignments");
        migrationBuilder.DropColumn(name: "LastAppliedLifecycleVersion", table: "Assignments");
    }
}
