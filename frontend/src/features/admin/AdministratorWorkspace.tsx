
import UserAdministrationWorkspace from "./UserAdministrationWorkspace";
import AuditHistoryWorkspace from "./AuditHistoryWorkspace";

export default function AdministratorWorkspace() {
  return (
    <>
      <UserAdministrationWorkspace />
      <AuditHistoryWorkspace />
    </>
  );
}
