// Une réponse illisible (même en 2xx) ne prouve pas l'échec de l'écriture.
export function uncertainWrite({ status }: { status: number }): boolean {
    return status === 0 || status === 408 || status >= 500 || (status >= 200 && status < 300);
}
