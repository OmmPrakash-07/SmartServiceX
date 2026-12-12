using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Infrastructure;
using Microsoft.EntityFrameworkCore.Migrations;
using dotnet_service.Data;

#nullable disable

namespace dotnet_service.Migrations;

[DbContext(typeof(SmartServiceDbContext))]
[Migration("20261213000100_AssignmentUniqueness")]
partial class AssignmentUniqueness
{
    protected override void BuildTargetModel(ModelBuilder modelBuilder)
    {
        modelBuilder.HasAnnotation("ProductVersion", "10.0.12");
        modelBuilder.Entity("dotnet_service.Models.Employee", b =>
        {
            b.Property<int>("Id").ValueGeneratedOnAdd().HasColumnType("integer");
            b.Property<DateTime>("CreatedAt").HasColumnType("timestamp with time zone");
            b.Property<string>("Department").IsRequired().HasColumnType("text");
            b.Property<string>("Designation").IsRequired().HasColumnType("text");
            b.Property<string>("Email").IsRequired().HasColumnType("text");
            b.Property<bool>("IsAvailable").HasColumnType("boolean");
            b.Property<string>("Name").IsRequired().HasColumnType("text");
            b.HasKey("Id");
            b.HasIndex("Email").IsUnique();
            b.ToTable("Employees");
        });
        modelBuilder.Entity("dotnet_service.Models.Assignment", b =>
        {
            b.Property<int>("Id").ValueGeneratedOnAdd().HasColumnType("integer");
            b.Property<DateTime>("AssignedAt").HasColumnType("timestamp with time zone");
            b.Property<long>("ComplaintId").HasColumnType("bigint");
            b.Property<int>("EmployeeId").HasColumnType("integer");
            b.Property<string>("Status").IsRequired().HasColumnType("text");
            b.HasKey("Id");
            b.HasIndex("ComplaintId").IsUnique();
            b.HasIndex("EmployeeId");
            b.ToTable("Assignments");
        });
        modelBuilder.Entity("dotnet_service.Models.Assignment", b =>
        {
            b.HasOne("dotnet_service.Models.Employee", "Employee").WithMany().HasForeignKey("EmployeeId").OnDelete(DeleteBehavior.Restrict).IsRequired();
            b.Navigation("Employee");
        });
    }
}
