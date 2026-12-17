import { useEffect, useRef, useState } from "react";
import { Link, useParams } from "react-router-dom";
import type { LucideIcon } from "lucide-react";
import {
  ClipboardCheck,
  ClipboardList,
  NotebookPen,
  Pencil,
  Phone,
  Smile,
  Stethoscope,
  User,
  UserCheck,
  Users,
  UserX,
  Wallet,
} from "lucide-react";
import { Button } from "@/modules/core/ui/button";
import { cn } from "@/modules/core/utils/cn";
import { buttonVariants } from "@/modules/core/ui/button-variants";
import { ConfirmDialog } from "@/modules/core/ui/confirm-dialog";
import { Breadcrumbs } from "@/modules/core/components/Breadcrumbs";
import { InfoCard, InfoGroup, InfoRow } from "@/modules/core/components/InfoCard";
import { longCalendarDateLabel } from "@/modules/core/utils/dateLabel";
import { patientsListPath } from "@/modules/patients/utils/listNavigation";
import {
  clinicalHistoryPath,
  consultationNotesPath,
  dentalChartPath,
  patientAccountPath,
  patientEditPath,
  treatmentPlanPath,
  treatmentsPath,
} from "@/routes/paths";
import {
  useDeactivatePatient,
  usePatient,
  useReactivatePatient,
} from "@/modules/patients/hooks/usePatientsApi";
import { PatientAvatar } from "./PatientAvatar";
import { PatientStatusBadge } from "./PatientStatusBadge";
import { PatientMinorBadge } from "./PatientMinorBadge";
import { PatientDetailSkeleton } from "./PatientDetailSkeleton";
import { PatientNotFound } from "./PatientNotFound";
import { ageLabel, documentLabel, joinOrDash } from "./patientDisplay";
import { guardianRelationshipOptions, labelOf, sexOptions } from "./patientOptions";
import { PageContainer } from "@/modules/core/components/PageContainer";

/** En la ficha, un dato que el paciente no tiene se lee así (update-patient-detail-layout, "Dato vacío"). */
const EMPTY = "No registrado";

/** Los seis módulos, en el orden del spec. "Cuenta" va última: es administrativa, no clínica (design D3). */
function patientModules(id: number): { label: string; icon: LucideIcon; to: string }[] {
  return [
    { label: "Historia Clínica", icon: ClipboardList, to: clinicalHistoryPath(id) },
    { label: "Consultas", icon: NotebookPen, to: consultationNotesPath(id) },
    { label: "Odontograma", icon: Smile, to: dentalChartPath(id) },
    { label: "Plan", icon: ClipboardCheck, to: treatmentPlanPath(id) },
    { label: "Tratamientos", icon: Stethoscope, to: treatmentsPath(id) },
    { label: "Cuenta", icon: Wallet, to: patientAccountPath(id) },
  ];
}

/** Feature de la consulta de una ficha: datos, módulos y acciones de edición/baja/reactivación. */
export function PatientDetail() {
  const params = useParams();
  const id = Number(params.id);

  const { data: patient, isLoading, isError } = usePatient(id);
  const deactivate = useDeactivatePatient();
  const reactivate = useReactivatePatient();
  const [confirmingBaja, setConfirmingBaja] = useState(false);

  /*
    Foco al cerrar la confirmación (design D4). Radix solo lo devuelve a un `DialogTrigger`, y "Dar de baja" abre el
    diálogo con un `onClick`: sin esto el foco cae al `body`. Al cancelar vuelve a "Dar de baja"; tras una baja
    exitosa ese botón desaparece, así que se marca aquí y, cuando la ficha ya llega dada de baja, se enfoca "Reactivar".
    La marca vive solo dentro de un ciclo de baja: se limpia al volver a abrir la confirmación o al reactivar, así una
    baja que el servidor no llegó a reflejar no roba el foco más tarde.
  */
  const justDeactivated = useRef(false);
  const deactivateRef = useRef<HTMLButtonElement>(null);
  const reactivateRef = useRef<HTMLButtonElement>(null);
  const inactive = patient?.status === "INACTIVE";
  useEffect(() => {
    if (inactive && justDeactivated.current) {
      justDeactivated.current = false;
      reactivateRef.current?.focus();
    }
  }, [inactive]);

  if (isLoading) return <PatientDetailSkeleton />;
  if (isError || !patient) return <PatientNotFound />;

  return (
    <PageContainer>
      <Breadcrumbs items={[{ label: "Pacientes", to: patientsListPath() }, { label: "Ficha del paciente" }]} />

      <header className="flex flex-col gap-4 rounded-2xl border bg-card p-5 shadow-xs sm:flex-row sm:items-center sm:justify-between">
        <div className="flex min-w-0 flex-1 items-center gap-4">
          <PatientAvatar fullName={patient.fullName!} muted={inactive} className="size-16 rounded-xl border text-xl" />
          <div className="min-w-0 flex-1">
            <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
              <h1 className="min-w-0 break-words text-xl font-bold tracking-tight sm:text-2xl">{patient.fullName}</h1>
              {patient.minor ? <PatientMinorBadge /> : null}
            </div>
            <div className="mt-1.5 flex flex-wrap items-center gap-2 text-sm text-muted-foreground">
              <PatientStatusBadge status={patient.status} />
              {patient.birthDate ? <span>· {ageLabel(patient.birthDate)}</span> : null}
            </div>
          </div>
        </div>
        {/*
          Acciones visibles (design D4): Editar y, según el estado, Dar de baja o Reactivar. "Dar de baja" no se
          deshabilita durante la baja: el diálogo ya impide pulsarlo, y deshabilitado no podría recibir el foco de vuelta.
        */}
        <div className="grid grid-cols-2 gap-2 sm:flex sm:shrink-0">
          <Link
            to={patientEditPath(id)}
            className={buttonVariants({ variant: inactive ? "outline" : "default", size: "lg" })}
          >
            <Pencil aria-hidden="true" className="size-4" />
            Editar
          </Link>
          {inactive ? (
            <Button ref={reactivateRef} size="lg" disabled={reactivate.isPending} onClick={() => {
                justDeactivated.current = false;
                reactivate.mutate(id);
              }}
            >
              <UserCheck aria-hidden="true" className="size-4" />
              Reactivar
            </Button>
          ) : (
            <Button
              ref={deactivateRef}
              variant="outline"
              size="lg"
              onClick={() => {
                justDeactivated.current = false;
                setConfirmingBaja(true);
              }}
            >
              <UserX aria-hidden="true" className="size-4" />
              Dar de baja
            </Button>
          )}
        </div>
      </header>

      {/* Módulos (design D2): de a 2, 3 o 6 según el ancho de la sección, así nunca queda una fila incompleta. */}
      <section className="@container flex flex-col gap-3">
        <h2 className="text-base font-semibold">Módulos del paciente</h2>
        <nav aria-label="Módulos del paciente" className="grid grid-cols-2 gap-2 @xl:grid-cols-3 @4xl:grid-cols-6">
          {patientModules(id).map(({ label, icon: Icon, to }) => (
            <Link
              key={label}
              to={to}
              className={cn(
                buttonVariants({ variant: "outline", size: "lg" }),
                "h-auto min-h-11 whitespace-normal px-3 py-2.5 text-center",
              )}
            >
              <Icon aria-hidden="true" className="size-4 shrink-0" />
              {label}
            </Link>
          ))}
        </nav>
      </section>

      <section className="flex flex-col gap-3">
        <h2 className="text-base font-semibold">Información general</h2>

        <InfoGroup>
          <InfoCard title="Datos personales" icon={User} headingLevel="h3" bare ruled emptyLabel={EMPTY}>
            <InfoRow label="Documento" value={documentLabel(patient)} />
            <InfoRow
              label="Fecha de nacimiento"
              value={patient.birthDate ? longCalendarDateLabel(patient.birthDate) : undefined}
            />
            <InfoRow label="Sexo" value={labelOf(sexOptions, patient.sex)} />
          </InfoCard>
          <InfoCard title="Contacto" icon={Phone} headingLevel="h3" bare ruled emptyLabel={EMPTY}>
            <InfoRow label="Teléfono" value={patient.phone} />
            <InfoRow label="Correo" value={patient.email} />
            <InfoRow label="Dirección" value={patient.address} />
          </InfoCard>
        </InfoGroup>

        {/*
          Aviso NO bloqueante (update-patients D1): el teléfono es legítimamente compartido entre
          pacientes de una misma familia. No es un error — solo información.
        */}
        {patient.phoneSharedWithOtherPatients ? (
          <div className="flex items-center gap-3 rounded-2xl border bg-accent px-4 py-3 text-sm text-accent-foreground">
            <Users aria-hidden="true" className="size-4 shrink-0" />
            <span>Este teléfono también está registrado a nombre de otro paciente de la clínica.</span>
          </div>
        ) : null}

        <InfoGroup>
          {patient.guardianName || patient.guardianPhone ? (
            <InfoCard title="Responsable" icon={Users} headingLevel="h3" bare ruled emptyLabel={EMPTY}>
              <InfoRow label="Nombre" value={patient.guardianName} />
              <InfoRow label="Parentesco" value={labelOf(guardianRelationshipOptions, patient.guardianRelationship)} />
              <InfoRow label="Teléfono" value={patient.guardianPhone} />
              <InfoRow label="Documento" value={patient.guardianDocument} />
            </InfoCard>
          ) : null}
          <InfoCard title="Contacto de emergencia" icon={Phone} headingLevel="h3" bare ruled emptyLabel={EMPTY}>
            <InfoRow label="Nombre" value={patient.emergencyContactName} />
            <InfoRow label="Parentesco" value={patient.emergencyContactRelationship} />
            <InfoRow label="Teléfono" value={patient.emergencyContactPhone} />
          </InfoCard>
        </InfoGroup>

        <InfoCard
          title={patient.anamnesisFrozen ? "Anamnesis al dar de alta" : "Anamnesis"}
          icon={ClipboardList}
          headingLevel="h3"
          ruled
          columns={3}
          emptyLabel={EMPTY}
          badge={
            patient.anamnesisFrozen ? (
              <span className="inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-medium text-muted-foreground">
                Solo lectura
              </span>
            ) : null
          }
          footer={
            patient.anamnesisFrozen ? (
              <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                <p className="text-muted-foreground">
                  Registrada al dar de alta, sin autoría clínica. Ya no se edita: lo nuevo se registra en la consulta.
                </p>
                <Link
                  to={consultationNotesPath(id)}
                  className={cn(buttonVariants({ variant: "outline" }), "min-h-11 self-start sm:self-auto")}
                >
                  Ir a Consultas
                </Link>
              </div>
            ) : null
          }
        >
          <InfoRow label="Alergias" value={joinOrDash(patient.allergies)} />
          <InfoRow label="Condiciones" value={joinOrDash(patient.conditions)} />
          <InfoRow label="Medicación actual" value={joinOrDash(patient.currentMedication)} />
        </InfoCard>
      </section>

      {/*
        Dar de baja ARCHIVA (design.md D4): es reversible y no destruye nada, así que NO usa el
        rojo destructivo — sería exagerar la consecuencia. El texto dice qué pasa de verdad, en vez
        de un "¿estás seguro?" que no informa.
      */}
      <ConfirmDialog
        open={confirmingBaja}
        onOpenChange={setConfirmingBaja}
        title={`¿Dar de baja a ${patient.fullName}?`}
        description="Dejará de aparecer en el listado, pero su ficha y su historia clínica se conservan. Puedes reactivarlo cuando vuelva."
        confirmLabel="Dar de baja"
        pending={deactivate.isPending}
        onCloseAutoFocus={(event) => {
          event.preventDefault();
          if (!justDeactivated.current) deactivateRef.current?.focus();
        }}
        onConfirm={() =>
          deactivate.mutate(id, {
            onSuccess: () => {
              justDeactivated.current = true;
              setConfirmingBaja(false);
            },
          })
        }
      />
    </PageContainer>
  );
}
