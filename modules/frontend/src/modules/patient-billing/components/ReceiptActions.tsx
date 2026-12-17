import { useState } from "react";
import { Download, MessageCircle, Share2 } from "lucide-react";
import { Button } from "@/modules/core/ui/button";
import { buttonVariants } from "@/modules/core/ui/button-variants";
import { downloadFile } from "@/modules/core/utils/downloadFile";

/**
 * Entregar la constancia. "Compartir" se ofrece por lo que el dispositivo admite, no por si es un celular
 * (add-patient-billing D7); descargar, siempre. El sistema no envía nada por su cuenta.
 */
export function ReceiptActions({ file, whatsappUrl }: { file: File; whatsappUrl: string | null }) {
  const [shareFailed, setShareFailed] = useState(false);
  const canShare = typeof navigator.canShare === "function" && navigator.canShare({ files: [file] });

  const share = async () => {
    setShareFailed(false);
    try {
      await navigator.share({ files: [file] });
    } catch (error) {
      // Cerrar el menú sin elegir no es un error.
      if ((error as { name?: string } | null)?.name !== "AbortError") setShareFailed(true);
    }
  };

  return (
    <div className="flex flex-col gap-2">
      {canShare ? (
        <Button size="lg" onClick={() => void share()}>
          <Share2 className="size-4" aria-hidden="true" />
          Compartir
        </Button>
      ) : null}
      <Button size="lg" variant={canShare ? "outline" : "default"} onClick={() => downloadFile(file)}>
        <Download className="size-4" aria-hidden="true" />
        Descargar PDF
      </Button>
      {whatsappUrl ? (
        <>
          <a
            href={whatsappUrl}
            target="_blank"
            rel="noopener noreferrer"
            className={buttonVariants({ variant: "outline", size: "lg" })}
          >
            <MessageCircle className="size-4" aria-hidden="true" />
            Abrir WhatsApp
          </a>
          <p className="text-xs text-muted-foreground">
            Abre el chat con el mensaje escrito. El PDF no va incluido: descárgalo antes y adjúntalo tú.
          </p>
        </>
      ) : null}
      {shareFailed ? (
        <p role="alert" className="text-sm text-destructive">
          No se pudo compartir. Descarga el PDF y envíalo desde tu dispositivo.
        </p>
      ) : null}
    </div>
  );
}
