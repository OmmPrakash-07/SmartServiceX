using Microsoft.EntityFrameworkCore.Migrations;

#nullable disable

namespace dotnet_service.Migrations;

public partial class AssignmentUniqueness : Migration
{
    protected override void Up(MigrationBuilder migrationBuilder)
    {
        migrationBuilder.CreateIndex(
            name: "IX_Assignments_ComplaintId",
            table: "Assignments",
            column: "ComplaintId",
            unique: true);
    }

    protected override void Down(MigrationBuilder migrationBuilder)
    {
        migrationBuilder.DropIndex(
            name: "IX_Assignments_ComplaintId",
            table: "Assignments");
    }
}
